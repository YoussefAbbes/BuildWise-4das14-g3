package com.dynamika.buildwise.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.notification.events.NotificationEventListener;
import com.dynamika.buildwise.notification.events.UserRegistered;
import com.dynamika.buildwise.notification.model.Notification;
import com.dynamika.buildwise.notification.repository.NotificationRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

// Qui peut faire quoi (security/RoleRules). Sécurité allumée, sauf dans SecurityOff. MongoDB et Redis simulés.
@SpringBootTest(properties = {"buildwise.security.enabled=true", "buildwise.events.enabled=true",
        "spring.rabbitmq.listener.simple.auto-startup=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RoleRulesTests {

    static final String COMPANY = "c0000000-0000-0000-0000-00000000000a";
    static final Map<String, String> ROLES = Map.of("ADMIN", "ADMIN", "PM", "PROJECT_MANAGER", "SITE", "SITE_MANAGER",
            "ACHATS", "PURCHASING_MANAGER", "DIR", "EXECUTIVE");

    @Autowired MockMvc mvc;
    @MockitoBean NotificationRepository repo;
    @MockitoBean StringRedisTemplate redis;
    @MockitoBean ValueOperations<String, String> ops;
    @Autowired NotificationEventListener listener;

    static final UUID ME = UUID.fromString("10000000-0000-0000-0000-00000000000a");
    static final UUID OTHER = UUID.fromString("10000000-0000-0000-0000-00000000000b");
    static final UUID MINE = UUID.fromString("b0000000-0000-0000-0000-00000000000a");
    static final UUID THEIRS = UUID.fromString("b0000000-0000-0000-0000-00000000000b");

    @BeforeEach
    void oneMessageEach() {
        when(redis.opsForValue()).thenReturn(ops);
        when(repo.save(any())).then(returnsFirstArg());
        for (Notification n : List.of(message(MINE, ME), message(THEIRS, OTHER))) {
            when(repo.findById(n.id())).thenReturn(Optional.of(n));
        }
    }

    static Notification message(UUID id, UUID userId) {
        return new Notification(id, userId, "LOW_STOCK", "Stock faible", "12 sacs", false, null, Instant.now());
    }

    static RequestPostProcessor caller(String subject, String... roles) {
        return jwt().jwt(t -> t.subject(subject).claim("companyId", COMPANY)
                .claim("realm_access", Map.of("roles", List.of(roles))));
    }

    // Les cinq rôles sur chaque route. Un id inconnu et un corps vide : un rôle autorisé reçoit 200, 400 ou 404,
    // jamais 403 ; un rôle refusé reçoit 403 avant toute lecture.
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "POST  | /notifications           | ADMIN",
            "PATCH | /notifications/{id}/read | ADMIN PM SITE ACHATS DIR"})
    void everyRoleOnEveryRoute(String method, String url, String allowed) throws Exception {
        String path = url.replace("{id}", UUID.randomUUID().toString());
        for (String role : ROLES.keySet()) {
            MockHttpServletResponse answer = send(method, path, caller("u1", ROLES.get(role), "offline_access"));
            if (List.of(allowed.split(" ")).contains(role)) {
                assertThat(answer.getStatus()).as(role).isIn(200, 201, 400, 404);
            } else {
                assertThat(answer.getStatus()).as(role).isEqualTo(403);
                assertThat(answer.getContentType()).isEqualTo("application/problem+json");
                assertThat(answer.getContentAsString(StandardCharsets.UTF_8)).contains("Le rôle ", " ne peut pas ");
            }
        }
        // le jeton d'un super administrateur porte aussi ADMIN (rôle composé dans Keycloak)
        assertThat(send(method, path, caller("u1", "SUPER_ADMIN", "ADMIN")).getStatus()).as("SUPER_ADMIN")
                .isIn(200, 201, 400, 404);
        assertThat(send(method, path, caller("u1", "offline_access")).getStatus()).as("aucun rôle").isEqualTo(403);
        assertThat(send(method, path, jwt()).getStatus()).as("pas de realm_access").isEqualTo(403);
    }

    MockHttpServletResponse send(String method, String path, RequestPostProcessor caller) throws Exception {
        return mvc.perform(request(HttpMethod.valueOf(method), path).contentType(MediaType.APPLICATION_JSON)
                .content("{}").with(caller)).andReturn().getResponse();
    }

    @Test
    void actuatorAndSwaggerAreNeverRefused() throws Exception {
        for (String url : List.of("/actuator/info", "/v3/api-docs", "/swagger-ui/index.html")) {
            mvc.perform(get(url)).andExpect(status().isOk());
            mvc.perform(get(url).with(jwt())).andExpect(status().isOk());
        }
    }

    @Test
    void everyoneReadsOnlyHisOwnInbox() throws Exception {
        for (String role : ROLES.values()) {
            RequestPostProcessor me = caller(ME.toString(), role);
            for (String url : List.of("/notifications", "/notifications/unread-count")) {
                mvc.perform(get(url).param("userId", ME.toString()).with(me)).andExpect(status().isOk());
                mvc.perform(get(url).param("userId", OTHER.toString()).with(me)).andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.detail").value("Vous ne pouvez consulter que vos propres notifications."));
            }
            mvc.perform(patch("/notifications/read-all").param("userId", ME.toString()).with(me)).andExpect(status().isOk());
            mvc.perform(patch("/notifications/read-all").param("userId", OTHER.toString()).with(me))
                    .andExpect(status().isForbidden());
            mvc.perform(patch("/notifications/" + MINE + "/read").with(me)).andExpect(status().isOk());
            mvc.perform(patch("/notifications/" + THEIRS + "/read").with(me)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("notification introuvable : " + THEIRS));
        }
        verify(repo, never()).findByUserIdOrderByCreatedAtDesc(OTHER);
        verify(repo, never()).findByUserIdAndReadFalseOrderByCreatedAtDesc(OTHER);
        mvc.perform(get("/notifications").param("userId", ME.toString()).with(caller(ME.toString(), "offline_access")))
                .andExpect(status().isForbidden());
    }

    // Un compte n'écrit pas dans la boîte d'un autre ; l'administrateur le peut.
    @Test
    void onlyTheAdministratorWritesToAnotherUser() throws Exception {
        mvc.perform(request(HttpMethod.POST, "/notifications").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + OTHER + "\",\"type\":\"LOW_STOCK\",\"title\":\"Stock faible\"}")
                        .with(caller(ME.toString(), "SITE_MANAGER")))
                .andExpect(status().isForbidden());
        mvc.perform(request(HttpMethod.POST, "/notifications").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + OTHER + "\",\"type\":\"LOW_STOCK\",\"title\":\"Stock faible\"}")
                        .with(caller(ME.toString(), "ADMIN")))
                .andExpect(status().isCreated());
    }

    // Aucun jeton dans le thread du listener : le message de bienvenue est créé.
    @Test
    void theListenerStillCreatesTheWelcomeMessage() {
        listener.onUserRegistered(new UserRegistered(OTHER, "nadia@buildwise.tn", null));
        verify(repo).save(any());
    }

    @Nested
    @TestPropertySource(properties = "buildwise.security.enabled=false")
    class SecurityOff {
        @Autowired MockMvc open;

        @Test
        void nothingIsRefused() throws Exception {
            open.perform(get("/notifications").param("userId", OTHER.toString())).andExpect(status().isOk());
            open.perform(patch("/notifications/" + THEIRS + "/read")).andExpect(status().isOk());
            open.perform(patch("/notifications/read-all").param("userId", OTHER.toString())).andExpect(status().isOk());
        }
    }
}
