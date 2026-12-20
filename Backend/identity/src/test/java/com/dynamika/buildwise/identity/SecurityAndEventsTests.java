package com.dynamika.buildwise.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.identity.client.KeycloakAdminClient;
import com.dynamika.buildwise.identity.events.UserRegistered;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

// Les deux interrupteurs allumés (IdentityApplicationTests couvre le cas par défaut : éteints).
// Keycloak et RabbitTemplate simulés : ni Keycloak ni RabbitMQ nécessaires.
@SpringBootTest(properties = {"buildwise.security.enabled=true", "buildwise.events.enabled=true"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAndEventsTests {

    static final String C1 = "c0000000-0000-0000-0000-000000000001";
    static final String K = "10000000-0000-0000-0000-0000000000aa";

    @Autowired MockMvc mvc;
    @MockitoBean KeycloakAdminClient keycloak;
    @MockitoBean RabbitTemplate rabbit;

    static String registration(String email) {
        return "{\"email\":\"" + email + "\",\"fullName\":\"Test Evenement\",\"password\":\"Secret-1234\","
                + "\"role\":\"SITE_MANAGER\",\"companyId\":\"" + C1 + "\"}";
    }

    // Depuis RoleRules, un jeton sans rôle est refusé.
    static RequestPostProcessor as(String role) {
        return jwt().jwt(t -> t.claim("realm_access", Map.of("roles", List.of(role))));
    }

    @Test
    void withoutATokenOnlyAuthHealthAndSwaggerAnswer() throws Exception {
        mvc.perform(get("/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/companies")).andExpect(status().isUnauthorized());
        mvc.perform(post("/registrations").contentType(MediaType.APPLICATION_JSON).content(registration("a@b.tn")))
                .andExpect(status().isUnauthorized());
        verify(keycloak, never()).create(any(), any(), any(), any(), any());

        // /auth/login reste ouvert : le corps vide est refusé par la validation (400), pas par la sécurité (401)
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    @Test
    void registrationAnnouncesUserRegistered() throws Exception {
        when(keycloak.create(any(), any(), any(), any(), any())).thenReturn(K);
        mvc.perform(get("/companies").with(as("ADMIN"))).andExpect(status().isOk());
        mvc.perform(post("/registrations").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(registration("evenement@buildwise.tn")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.keycloakId").value(K));

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(rabbit).convertAndSend(eq("buildwise.events"), eq("user.registered"), event.capture(),
                any(MessagePostProcessor.class));
        UserRegistered sent = (UserRegistered) event.getValue();
        assertThat(sent.userId()).isEqualTo(K);
        assertThat(sent.email()).isEqualTo("evenement@buildwise.tn");
        assertThat(sent.companyId()).isEqualTo(UUID.fromString(C1));
    }

    // RabbitMQ éteint : l'inscription réussit quand même, et le compte Keycloak n'est pas supprimé.
    @Test
    void aBrokerFailureDoesNotUndoTheRegistration() throws Exception {
        when(keycloak.create(any(), any(), any(), any(), any())).thenReturn("10000000-0000-0000-0000-0000000000ab");
        doThrow(new AmqpConnectException(new java.net.ConnectException("Connection refused")))
                .when(rabbit).convertAndSend(any(String.class), any(String.class), any(Object.class),
                        any(MessagePostProcessor.class));
        mvc.perform(post("/registrations").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(registration("sans-rabbit@buildwise.tn")))
                .andExpect(status().isCreated());
        verify(keycloak, never()).undoCreate(any(), any());
    }
}
