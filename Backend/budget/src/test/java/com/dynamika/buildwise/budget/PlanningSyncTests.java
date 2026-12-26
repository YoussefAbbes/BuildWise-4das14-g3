package com.dynamika.buildwise.budget;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import com.dynamika.buildwise.budget.client.ProgressSource;
import com.dynamika.buildwise.budget.enums.Category;
import com.dynamika.buildwise.budget.events.BudgetEventListener;
import com.dynamika.buildwise.budget.events.BudgetOverrunRisk;
import com.dynamika.buildwise.budget.events.HoursLogged;
import com.dynamika.buildwise.budget.exception.NotFoundException;
import com.dynamika.buildwise.budget.exception.UpstreamException;
import com.dynamika.buildwise.budget.model.BudgetLine;
import com.dynamika.buildwise.budget.repository.BudgetLineRepository;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

// buildwise.sync.enabled=true contre un faux planning (un serveur HTTP dans le test) : une réponse par chantier.
// read-timeout à 500 ms pour un test rapide ; minimum-number-of-calls haut : le disjoncteur ne s'ouvre que
// quand le test le force. Événements allumés sans RabbitMQ (auto-startup=false, RabbitTemplate simulé).
@SpringBootTest(properties = {"buildwise.sync.enabled=true", "buildwise.events.enabled=true",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.cloud.openfeign.client.config.planning.read-timeout=500",
        "resilience4j.circuitbreaker.configs.default.minimum-number-of-calls=100"})
@ActiveProfiles("test")
class PlanningSyncTests {

    static final UUID HALF = UUID.fromString("e2000000-0000-0000-0000-000000000050");
    static final UUID UNKNOWN = UUID.fromString("e2000000-0000-0000-0000-000000000404");
    static final UUID SLOW = UUID.fromString("e2000000-0000-0000-0000-000000000408");
    static final UUID BROKEN = UUID.fromString("e2000000-0000-0000-0000-000000000500");
    static final UUID GARBLED = UUID.fromString("e2000000-0000-0000-0000-000000000502");
    static final UUID NO_TOKEN = UUID.fromString("e2000000-0000-0000-0000-000000000401");
    static final UUID FORBIDDEN = UUID.fromString("e2000000-0000-0000-0000-000000000403");

    static HttpServer planning;
    static volatile String lastAuthorization;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        planning = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        Map<UUID, Integer> statuses = Map.of(HALF, 200, SLOW, 200, BROKEN, 500, GARBLED, 200, NO_TOKEN, 401,
                FORBIDDEN, 403);
        planning.createContext("/projects/", ex -> {
            String[] parts = ex.getRequestURI().getPath().split("/");   // "", projects, {id}, progress
            UUID id = UUID.fromString(parts[2]);
            lastAuthorization = ex.getRequestHeaders().getFirst("Authorization");
            if (id.equals(SLOW)) {
                try { Thread.sleep(2000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
            int code = parts.length == 4 && parts[3].equals("progress") ? statuses.getOrDefault(id, 404) : 404;
            // la forme de ProjectProgress de planning
            String json = id.equals(GARBLED) ? "pas du json"
                    : "{\"projectId\":\"" + id + "\",\"progress\":50,\"tasks\":4,\"done\":2}";
            byte[] body = (code == 200 ? json : "{}").getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            try {
                ex.sendResponseHeaders(code, body.length);
                ex.getResponseBody().write(body);
            } catch (java.io.IOException ignored) {
                // le client a déjà abandonné (délai dépassé)
            }
            ex.close();
        });
        // un thread par requête : le chantier lent ne bloque pas les suivants
        planning.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        planning.start();
        r.add("spring.cloud.discovery.client.simple.instances.planning[0].uri",
                () -> "http://127.0.0.1:" + planning.getAddress().getPort());
    }

    @AfterAll
    static void stop() { planning.stop(0); }

    @Autowired ProgressSource progress;
    @Autowired BudgetEventListener listener;
    @Autowired BudgetLineRepository lines;
    @Autowired Resilience4JCircuitBreakerFactory cbFactory;
    @MockitoBean RabbitTemplate rabbit;

    // Avancement 50 % : 185 dépensés projettent 370 ; budget 300 -> risque, écart 70.
    @Test
    void progressFeedsTheProjection() {
        BudgetLine line = new BudgetLine();
        line.setProjectId(HALF);
        line.setCategory(Category.LABOR);
        line.setAmount(new BigDecimal("300.00"));
        lines.save(line);

        listener.onHoursLogged(new HoursLogged(HALF, new BigDecimal("10"), new BigDecimal("18.50"), null),
                UUID.randomUUID().toString());

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(rabbit).convertAndSend(eq("buildwise.events"), eq("budget.overrun-risk"), event.capture(),
                any(MessagePostProcessor.class));
        BudgetOverrunRisk risk = (BudgetOverrunRisk) event.getValue();
        assertThat(risk.budget()).isEqualByComparingTo("300");
        assertThat(risk.projection()).isEqualByComparingTo("370");
        assertThat(risk.gap()).isEqualByComparingTo("70");
    }

    // Pendant une requête HTTP, son jeton part chez planning (OpenFeign recopie le contexte de la requête sur le thread du disjoncteur).
    @Test
    void theCallersTokenIsForwarded() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer jeton-de-test");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            assertThat(progress.progress(HALF)).hasValue(50);
            assertThat(lastAuthorization).isEqualTo("Bearer jeton-de-test");
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
        progress.progress(HALF);   // hors requête (listener RabbitMQ) : aucun jeton
        assertThat(lastAuthorization).isNull();
    }

    @Test
    void planningErrorsBecomeTheServiceExceptions() {
        assertThatThrownBy(() -> progress.progress(UNKNOWN)).isInstanceOf(NotFoundException.class)
                .hasMessage("chantier introuvable : " + UNKNOWN);
        assertStatus(BROKEN, HttpStatus.SERVICE_UNAVAILABLE);
        assertStatus(GARBLED, HttpStatus.BAD_GATEWAY);
        assertStatus(NO_TOKEN, HttpStatus.UNAUTHORIZED);
        assertStatus(FORBIDDEN, HttpStatus.FORBIDDEN);
    }

    // Le read-timeout coupe l'appel : 503 bien avant les 2 s du faux planning.
    @Test
    void aSlowPlanningGives503WithinTheReadTimeout() {
        long start = System.nanoTime();
        assertStatus(SLOW, HttpStatus.SERVICE_UNAVAILABLE);
        long ms = (System.nanoTime() - start) / 1_000_000;
        System.out.println("planning lent : 503 après " + ms + " ms");
        assertThat(ms).isLessThan(1800);
    }

    @Test
    void anOpenCircuitGives503WithoutCallingPlanning() {
        progress.progress(HALF);   // crée le disjoncteur
        CircuitBreaker cb = cbFactory.getCircuitBreakerRegistry().find("PlanningClientprogressUUID").orElseThrow();
        cb.transitionToForcedOpenState();
        try {
            lastAuthorization = "pas d'appel";
            assertStatus(HALF, HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(lastAuthorization).isEqualTo("pas d'appel");
        } finally {
            cb.transitionToClosedState();
        }
    }

    void assertStatus(UUID projectId, HttpStatus expected) {
        assertThatThrownBy(() -> progress.progress(projectId)).isInstanceOfSatisfying(UpstreamException.class,
                e -> assertThat(e.status()).isEqualTo(expected));
    }
}
