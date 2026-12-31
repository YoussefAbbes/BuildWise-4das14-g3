package com.dynamika.buildwise.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.identity.client.KeycloakAdminClient;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

// Qui peut faire quoi (security/RoleRules). Sécurité allumée, sauf dans SecurityOff.
@SpringBootTest(properties = "buildwise.security.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RoleRulesTests {

    static final String COMPANY = "c0000000-0000-0000-0000-00000000000a";
    static final Map<String, String> ROLES = Map.of("ADMIN", "ADMIN", "PM", "PROJECT_MANAGER", "SITE", "SITE_MANAGER",
            "ACHATS", "PURCHASING_MANAGER", "DIR", "EXECUTIVE");

    @Autowired MockMvc mvc;
    @MockitoBean KeycloakAdminClient keycloak;

    // du jeu d'exemple : l'utilisateur 1 et son compte Keycloak, deux entreprises
    static final String U1 = "80000000-0000-0000-0000-000000000001";
    static final String K1 = "10000000-0000-0000-0000-000000000001";
    static final String U2 = "80000000-0000-0000-0000-000000000002";
    static final String C1 = "c0000000-0000-0000-0000-000000000001";
    static final String C2 = "c0000000-0000-0000-0000-000000000002";
    static final List<String> NOT_ADMIN = List.of("PROJECT_MANAGER", "SITE_MANAGER", "PURCHASING_MANAGER", "EXECUTIVE");

    static RequestPostProcessor caller(String subject, String... roles) {
        return jwt().jwt(t -> t.subject(subject).claim("companyId", COMPANY)
                .claim("realm_access", Map.of("roles", List.of(roles))));
    }

    // Les cinq rôles sur chaque route. Un id inconnu et un corps vide : un rôle autorisé reçoit 200, 400 ou 404,
    // jamais 403 ; un rôle refusé reçoit 403 avant toute lecture.
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "GET    | /companies      | ADMIN",
            "POST   | /companies      | ADMIN",
            "PUT    | /companies/{id} | ADMIN",
            "DELETE | /companies/{id} | ADMIN",
            "GET    | /users          | ADMIN",
            "PUT    | /users/{id}     | ADMIN",
            "DELETE | /users/{id}     | ADMIN",
            "POST   | /registrations  | ADMIN",
            "GET    | /registrations/requests             | ADMIN",
            "POST   | /registrations/requests/{id}/acceptance | ADMIN",
            "POST   | /registrations/requests/{id}/refusal | ADMIN",
            "POST   | /users/{id}/access-link             | ADMIN"})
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

    static RequestPostProcessor userOfC1(String role) {
        return jwt().jwt(t -> t.subject(K1).claim("companyId", C1).claim("realm_access", Map.of("roles", List.of(role))));
    }

    @Test
    void everyoneReadsHisOwnCompanyAndTheAdminReadsAny() throws Exception {
        for (String role : NOT_ADMIN) {
            mvc.perform(get("/companies/" + C1).with(userOfC1(role))).andExpect(status().isOk());
            mvc.perform(get("/companies/" + C2).with(userOfC1(role))).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.detail").value("Vous ne pouvez consulter que votre propre entreprise."));
        }
        mvc.perform(get("/companies/" + C2).with(userOfC1("ADMIN"))).andExpect(status().isOk());
        // sans companyId dans le jeton, ou sans rôle : refusé
        mvc.perform(get("/companies/" + C1).with(jwt().jwt(t -> t.claim("realm_access",
                Map.of("roles", List.of("EXECUTIVE")))))).andExpect(status().isForbidden());
        mvc.perform(get("/companies/" + C1).with(userOfC1("offline_access"))).andExpect(status().isForbidden());
    }

    @Test
    void everyoneReadsHisOwnProfileAndTheAdminReadsAny() throws Exception {
        for (String role : NOT_ADMIN) {
            mvc.perform(get("/users/" + U1).with(userOfC1(role))).andExpect(status().isOk());
            for (String other : List.of(U2, UUID.randomUUID().toString())) {
                mvc.perform(get("/users/" + other).with(userOfC1(role))).andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.detail").value("Vous ne pouvez consulter que votre propre profil."));
            }
        }
        mvc.perform(get("/users/" + U2).with(userOfC1("ADMIN"))).andExpect(status().isOk());
        mvc.perform(get("/users/" + U1).with(userOfC1("offline_access"))).andExpect(status().isForbidden());
    }

    @Test
    void onlyASuperAdminManagesASuperAdmin() throws Exception {
        String superAdmin = "/users/80000000-0000-0000-0000-000000000004";
        String register = "{\"email\":\"boss@buildwise.tn\",\"fullName\":\"Un Boss\",\"role\":\"SUPER_ADMIN\",\"companyId\":\"" + C2 + "\"}";
        String promote = "{\"fullName\":\"Un Nom\",\"role\":\"SUPER_ADMIN\",\"companyId\":\"" + C2 + "\"}";
        String demote = promote.replace("SUPER_ADMIN", "EXECUTIVE");
        for (String[] call : new String[][] {{"POST", "/registrations", register}, {"PUT", "/users/" + U2, promote},
                {"PUT", superAdmin, promote}, {"PUT", superAdmin, demote}, {"DELETE", superAdmin, "{}"},
                {"POST", superAdmin + "/access-link", "{}"},
                {"POST", "/registrations/requests/" + UUID.randomUUID() + "/acceptance", "{\"role\":\"SUPER_ADMIN\"}"}}) {
            mvc.perform(request(HttpMethod.valueOf(call[0]), call[1]).contentType(MediaType.APPLICATION_JSON)
                            .content(call[2]).with(caller(K1, "ADMIN"))).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.detail").value(
                            "Seul un super administrateur peut gérer un compte super administrateur."));
        }
        verifyNoInteractions(keycloak);

        when(keycloak.create(any(), any(), any(), any(), any())).thenReturn("10000000-0000-0000-0000-0000000000bb");
        RequestPostProcessor boss = caller("10000000-0000-0000-0000-000000000004", "SUPER_ADMIN", "ADMIN");
        String created = "/users/" + JsonPath.read(mvc.perform(post("/registrations").with(boss)
                        .contentType(MediaType.APPLICATION_JSON).content(register)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("SUPER_ADMIN")).andReturn().getResponse().getContentAsString(), "$.id");
        assertThat(send("POST", created + "/access-link", boss).getStatus()).isEqualTo(201);
        mvc.perform(put(created).with(boss).contentType(MediaType.APPLICATION_JSON).content(demote))
                .andExpect(status().isOk());
        mvc.perform(put(created).with(boss).contentType(MediaType.APPLICATION_JSON).content(promote))
                .andExpect(status().isOk());
        assertThat(send("DELETE", created, boss).getStatus()).isEqualTo(204);
    }

    // /me et /auth : comme avant, même pour un jeton sans rôle.
    @Test
    void meAndAuthStayOpenToEveryCaller() throws Exception {
        mvc.perform(get("/me").with(jwt().jwt(t -> t.subject(K1)))).andExpect(status().isOk());
        for (String url : List.of("/auth/login", "/auth/access-requests", "/auth/password-links", "/auth/password")) {
            mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content("{}").with(jwt()))
                    .andExpect(status().isBadRequest());
            mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest());
        }
        // /me/** : à tous les comptes, jamais sans jeton
        for (String verb : List.of("PUT /me", "POST /me/password")) {
            String[] call = verb.split(" ");
            assertThat(send(call[0], call[1], jwt()).getStatus()).isEqualTo(400);
            mvc.perform(request(HttpMethod.valueOf(call[0]), call[1]).contentType(MediaType.APPLICATION_JSON)
                    .content("{}")).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @TestPropertySource(properties = "buildwise.security.enabled=false")
    class SecurityOff {
        @Autowired MockMvc open;

        @Test
        void nothingIsRefused() throws Exception {
            // ce service lit un jeton même quand la sécurité est éteinte (pour /me) : il ne change rien aux autres routes
            for (String url : List.of("/companies", "/users", "/users/" + U2, "/companies/" + C2)) {
                open.perform(get(url)).andExpect(status().isOk());
                open.perform(get(url).with(jwt())).andExpect(status().isOk());
            }
            open.perform(post("/registrations").contentType(MediaType.APPLICATION_JSON).content("{}").with(jwt()))
                    .andExpect(status().isBadRequest());
        }
    }
}
