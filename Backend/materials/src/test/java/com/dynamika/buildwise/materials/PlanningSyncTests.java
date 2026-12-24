package com.dynamika.buildwise.materials;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.materials.enums.OrderStatus;
import com.dynamika.buildwise.materials.model.MaterialOrder;
import com.dynamika.buildwise.materials.repository.MaterialOrderRepository;
import com.dynamika.buildwise.materials.repository.MaterialRepository;
import com.dynamika.buildwise.materials.repository.ShortageReportRepository;
import com.dynamika.buildwise.materials.repository.SiteStockRepository;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// buildwise.sync.enabled=true contre un faux planning (un serveur HTTP dans le test) : une réponse par chantier.
// read-timeout à 500 ms pour un test rapide ; minimum-number-of-calls haut : le disjoncteur ne s'ouvre que
// quand le test le force.
@SpringBootTest(properties = {"buildwise.sync.enabled=true",
        "spring.cloud.openfeign.client.config.planning.read-timeout=500",
        "resilience4j.circuitbreaker.configs.default.minimum-number-of-calls=100"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlanningSyncTests {

    static final UUID M1 = UUID.fromString("b0000000-0000-0000-0000-000000000001");
    static final UUID O1 = UUID.fromString("f2000000-0000-0000-0000-000000000001");
    static final UUID OK = UUID.fromString("d0000000-0000-0000-0000-000000000001");
    static final UUID UNKNOWN = UUID.fromString("d0000000-0000-0000-0000-000000000404");
    static final UUID SLOW = UUID.fromString("d0000000-0000-0000-0000-000000000408");
    static final UUID BROKEN = UUID.fromString("d0000000-0000-0000-0000-000000000500");
    static final UUID GARBLED = UUID.fromString("d0000000-0000-0000-0000-000000000502");
    static final UUID NO_TOKEN = UUID.fromString("d0000000-0000-0000-0000-000000000401");
    static final UUID FORBIDDEN = UUID.fromString("d0000000-0000-0000-0000-000000000403");

    static HttpServer planning;
    static volatile String lastAuthorization;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        planning = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        Map<String, Integer> statuses = Map.of("/projects/" + OK, 200, "/projects/" + SLOW, 200,
                "/projects/" + BROKEN, 500, "/projects/" + GARBLED, 200, "/projects/" + NO_TOKEN, 401,
                "/projects/" + FORBIDDEN, 403);
        planning.createContext("/projects/", ex -> {
            String path = ex.getRequestURI().getPath();
            lastAuthorization = ex.getRequestHeaders().getFirst("Authorization");
            if (path.endsWith(SLOW.toString())) {
                try { Thread.sleep(2000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
            int code = statuses.getOrDefault(path, 404);
            // la forme de ProjectResponse de planning
            String json = path.endsWith(GARBLED.toString()) ? "pas du json" : "{\"id\":\"" + OK
                    + "\",\"companyId\":\"c0000000-0000-0000-0000-000000000001\",\"name\":\"Résidence\","
                    + "\"address\":\"Tunis\",\"startDate\":\"2027-01-10\",\"endDate\":\"2027-06-30\",\"status\":\"PLANNED\"}";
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

    @Autowired MockMvc mvc;
    @Autowired Resilience4JCircuitBreakerFactory cbFactory;
    @MockitoBean MaterialRepository materials;
    @MockitoBean SiteStockRepository stocks;
    @MockitoBean ShortageReportRepository shortages;
    @MockitoBean MaterialOrderRepository orders;

    ResultActions order(UUID projectId) throws Exception {
        when(materials.existsById(M1)).thenReturn(true);
        when(orders.save(any())).then(returnsFirstArg());
        return mvc.perform(post("/material-orders").header("Authorization", "Bearer jeton-de-test")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectId\":\"" + projectId + "\",\"materialId\":\"" + M1 + "\",\"quantity\":50}"));
    }

    // Chantier connu : la commande est créée, et le jeton de l'appelant est arrivé chez planning.
    @Test
    void knownProjectPassesAndTheTokenIsForwarded() throws Exception {
        order(OK).andExpect(status().isCreated());
        assertThat(lastAuthorization).isEqualTo("Bearer jeton-de-test");
    }

    @Test
    void unknownProjectGives404InTheServiceFormat() throws Exception {
        order(UNKNOWN).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("chantier introuvable : " + UNKNOWN));
        // la ligne de stock aussi
        mvc.perform(post("/materials/" + M1 + "/site-stocks").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":\"" + UNKNOWN + "\",\"quantity\":120,\"threshold\":20}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("chantier introuvable : " + UNKNOWN));
        verify(stocks, never()).save(any());
    }

    @Test
    void planningErrorsArePassedOnOrBecome502Or503() throws Exception {
        order(BROKEN).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("planning indisponible"));
        order(GARBLED).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value("réponse de planning illisible"));
        order(NO_TOKEN).andExpect(status().isUnauthorized());
        order(FORBIDDEN).andExpect(status().isForbidden());
        verify(orders, never()).save(any());
    }

    // Le read-timeout coupe l'appel : 503 bien avant les 2 s du faux planning.
    @Test
    void aSlowPlanningGives503WithinTheReadTimeout() throws Exception {
        long start = System.nanoTime();
        order(SLOW).andExpect(status().isServiceUnavailable());
        long ms = (System.nanoTime() - start) / 1_000_000;
        System.out.println("planning lent : 503 après " + ms + " ms");
        assertThat(ms).isLessThan(1800);
    }

    @Test
    void anOpenCircuitGives503WithoutCallingPlanning() throws Exception {
        order(OK).andExpect(status().isCreated());   // crée le disjoncteur
        CircuitBreaker cb = cbFactory.getCircuitBreakerRegistry().find("PlanningClientprojectUUID").orElseThrow();
        cb.transitionToForcedOpenState();
        try {
            lastAuthorization = null;
            order(OK).andExpect(status().isServiceUnavailable());
            assertThat(lastAuthorization).isNull();
        } finally {
            cb.transitionToClosedState();
        }
    }

    // Livrer une commande sans changer de chantier n'appelle pas planning (ici : il le refuserait).
    @Test
    void updatingWithTheSameProjectDoesNotCallPlanning() throws Exception {
        when(materials.existsById(M1)).thenReturn(true);
        when(orders.save(any())).then(returnsFirstArg());
        when(orders.findById(O1)).thenReturn(
                Optional.of(new MaterialOrder(O1, UNKNOWN, M1, new BigDecimal("50"), OrderStatus.ORDERED)));
        mvc.perform(put("/material-orders/" + O1).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":\"" + UNKNOWN + "\",\"materialId\":\"" + M1
                                + "\",\"quantity\":50,\"status\":\"DELIVERED\"}"))
                .andExpect(status().isOk());
    }
}
