package com.dynamika.buildwise.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.notification.events.AccessRequested;
import com.dynamika.buildwise.notification.events.EventsConfig;
import com.dynamika.buildwise.notification.events.NotificationEventListener;
import com.dynamika.buildwise.notification.events.UserRegistered;
import com.dynamika.buildwise.notification.model.Notification;
import com.dynamika.buildwise.notification.repository.NotificationRepository;
import com.dynamika.buildwise.notification.service.NotificationService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// Les deux interrupteurs allumés (NotificationApplicationTests couvre le cas par défaut : éteints).
// auto-startup=false : le listener existe mais n'ouvre aucune connexion, aucun RabbitMQ nécessaire.
@SpringBootTest(properties = {"buildwise.security.enabled=true", "buildwise.events.enabled=true",
        "spring.rabbitmq.listener.simple.auto-startup=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAndEventsTests {

    static final UUID U1 = UUID.fromString("10000000-0000-0000-0000-000000000002");
    static final UUID C1 = UUID.fromString("c0000000-0000-0000-0000-000000000001");

    @Autowired MockMvc mvc;
    @Autowired NotificationEventListener listener;
    @Autowired MessageConverter converter;
    @Autowired List<Binding> bindings;
    @MockitoBean NotificationRepository repo;
    @MockitoBean StringRedisTemplate redis;

    @Test
    void withoutATokenOnlyActuatorAndSwaggerAnswer() throws Exception {
        mvc.perform(get("/notifications").param("userId", U1.toString())).andExpect(status().isUnauthorized());
        mvc.perform(get("/notifications").param("userId", U1.toString()).header("Authorization", "Bearer pas-un-jeton"))
                .andExpect(status().isUnauthorized());
        // /actuator/info et non /health : la santé interroge MongoDB, absent pendant les tests
        mvc.perform(get("/actuator/info")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearer.scheme").value("bearer"));
    }

    @Test
    void withATokenTheRequestPasses() throws Exception {
        when(repo.findByUserIdOrderByCreatedAtDesc(U1)).thenReturn(List.of());
        mvc.perform(get("/notifications").param("userId", U1.toString())
                        .with(jwt().jwt(t -> t.subject(U1.toString())
                                .claim("realm_access", Map.of("roles", List.of("SITE_MANAGER")))))).andExpect(status().isOk());
    }

    // UserRegistered -> un message de bienvenue non lu pour ce compte, et le compteur Redis est effacé.
    @Test
    void userRegisteredBecomesAWelcomeMessage() {
        when(repo.save(any())).then(returnsFirstArg());
        listener.onUserRegistered(new UserRegistered(U1, "nadia@buildwise.tn", C1));

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repo).save(saved.capture());
        assertThat(saved.getValue().userId()).isEqualTo(U1);
        assertThat(saved.getValue().type()).isEqualTo("USER_REGISTERED");
        assertThat(saved.getValue().read()).isFalse();
        assertThat(saved.getValue().message()).contains("nadia@buildwise.tn");
        verify(redis).delete(NotificationService.counterKey(U1));
    }

    // AccessRequested -> un message par administrateur, qui nomme la personne et l'entreprise.
    @Test
    void accessRequestedWarnsEachAdmin() {
        when(repo.save(any())).then(returnsFirstArg());
        UUID other = UUID.fromString("10000000-0000-0000-0000-000000000009");
        // le JSON tel qu'identity le publie : les ids y sont des textes
        MessageProperties json = new MessageProperties();
        json.setContentType("application/json");
        json.setInferredArgumentType(AccessRequested.class);
        AccessRequested event = (AccessRequested) converter.fromMessage(new Message(("{\"requestId\":\"" + C1
                + "\",\"companyName\":\"Carthage Travaux\",\"fullName\":\"Nadia Achats\",\"adminIds\":[\"" + U1
                + "\",\"" + other + "\"]}").getBytes(java.nio.charset.StandardCharsets.UTF_8), json));
        listener.onAccessRequested(event);

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repo, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(Notification::userId).containsExactly(U1, other);
        assertThat(saved.getAllValues()).allSatisfy(n -> {
            assertThat(n.type()).isEqualTo("ACCESS_REQUESTED");
            assertThat(n.title()).isEqualTo("Demande d'accès");
            assertThat(n.message()).contains("Nadia Achats", "Carthage Travaux");
            assertThat(n.read()).isFalse();
        });
        assertThat(bindings).anySatisfy(b -> {
            assertThat(b.getDestination()).isEqualTo(EventsConfig.ACCESS_REQUESTED_QUEUE)
                    .isEqualTo("notification.access-requested");
            assertThat(b.getRoutingKey()).isEqualTo("access.requested");
            assertThat(b.getExchange()).isEqualTo("buildwise.events");
        });
    }

    @Test
    void anAccessRequestWithoutAdminsIsIgnored() {
        listener.onAccessRequested(new AccessRequested(C1, "x", "y", null));
        listener.onAccessRequested(new AccessRequested(C1, "x", "y", List.of()));
        verify(repo, never()).save(any());
    }

    @Test
    void anEventWithoutAUserIsIgnored() {
        listener.onUserRegistered(new UserRegistered(null, "x@y.tn", C1));
        verify(repo, never()).save(any());
    }
}
