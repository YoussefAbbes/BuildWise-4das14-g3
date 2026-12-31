package com.dynamika.buildwise.materials;

import static java.util.Map.entry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.materials.files.FileStorageService;
import com.dynamika.buildwise.materials.repository.MaterialOrderRepository;
import com.dynamika.buildwise.materials.repository.MaterialRepository;
import com.dynamika.buildwise.materials.repository.ShortageReportRepository;
import com.dynamika.buildwise.materials.repository.SiteStockRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

// Chaque route du service avec chaque rôle (security/RoleRules). Jetons sans companyId : le filtre par entreprise
// (CompanyScopeTests) ne joue pas ici. Un rôle autorisé peut recevoir 404 ou 400 (rien en base, corps vide), jamais 403.
@SpringBootTest(properties = {"buildwise.security.enabled=true", "buildwise.events.enabled=true",
        "spring.rabbitmq.listener.simple.auto-startup=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RoleRulesTests {

    static final String PM = "PROJECT_MANAGER";
    static final String SITE = "SITE_MANAGER";
    static final String ACHATS = "PURCHASING_MANAGER";
    static final String DIR = "EXECUTIVE";

    static final Map<String, Set<String>> ALLOWED = Map.ofEntries(
            entry("GET /materials", Set.of(PM, SITE, ACHATS, DIR)),
            entry("GET /materials/{id}", Set.of(PM, SITE, ACHATS, DIR)),
            entry("POST /materials", Set.of(ACHATS)),
            entry("PUT /materials/{id}", Set.of(ACHATS)),
            entry("DELETE /materials/{id}", Set.of(ACHATS)),
            entry("GET /materials/{materialId}/site-stocks", Set.of(PM, SITE, ACHATS)),
            entry("GET /materials/{materialId}/site-stocks/{id}", Set.of(PM, SITE, ACHATS)),
            entry("POST /materials/{materialId}/site-stocks", Set.of(ACHATS)),
            entry("PUT /materials/{materialId}/site-stocks/{id}", Set.of(ACHATS)),
            entry("DELETE /materials/{materialId}/site-stocks/{id}", Set.of(ACHATS)),
            entry("GET /projects/{projectId}/material-stock", Set.of(PM, SITE, ACHATS)),
            entry("GET /material-shortages", Set.of(PM, SITE, ACHATS)),
            entry("GET /material-shortages/{id}", Set.of(PM, SITE, ACHATS)),
            entry("POST /material-shortages", Set.of(SITE)),
            entry("PUT /material-shortages/{id}", Set.of(SITE)),
            entry("DELETE /material-shortages/{id}", Set.of(SITE)),
            entry("GET /material-orders", Set.of(PM, ACHATS)),
            entry("GET /material-orders/{id}", Set.of(PM, ACHATS)),
            entry("POST /material-orders", Set.of(ACHATS)),
            entry("PUT /material-orders/{id}", Set.of(ACHATS)),
            entry("DELETE /material-orders/{id}", Set.of(ACHATS)),
            entry("GET /material-orders/{orderId}/delivery-notes", Set.of(PM, ACHATS)),
            entry("GET /material-orders/{orderId}/delivery-notes/{fileName}", Set.of(PM, ACHATS)),
            entry("GET /material-orders/{orderId}/delivery-notes/{fileName}/url", Set.of(PM, ACHATS)),
            entry("POST /material-orders/{orderId}/delivery-notes", Set.of(ACHATS)),
            entry("POST /material-orders/{orderId}/delivery-notes/upload-url", Set.of(ACHATS)),
            entry("DELETE /material-orders/{orderId}/delivery-notes/{fileName}", Set.of(ACHATS)));

    @Autowired MockMvc mvc;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;
    @MockitoBean RabbitTemplate rabbit;
    @MockitoBean MaterialRepository materials;
    @MockitoBean SiteStockRepository stocks;
    @MockitoBean ShortageReportRepository shortages;
    @MockitoBean MaterialOrderRepository orders;
    @MockitoBean FileStorageService storage;

    @BeforeEach
    void emptyBucket() {
        when(storage.download(any())).thenThrow(NoSuchKeyException.builder().build());   // 404
        when(storage.presignedGetUrl(any())).thenReturn("http://bucket");
        when(storage.presignedPutUrl(any(), any())).thenReturn("http://bucket");
    }

    static RequestPostProcessor as(String... roles) {
        return jwt().jwt(j -> j.claim("realm_access", Map.of("roles", List.of(roles))));
    }

    /** "PUT /x/{id}" : la requête, avec un id inconnu et un corps vide. */
    static AbstractMockHttpServletRequestBuilder<?> call(String route) {
        String method = route.substring(0, route.indexOf(' '));
        String path = route.substring(route.indexOf(' ') + 1).replaceAll("\\{\\w+}", UUID.randomUUID().toString());
        if (route.matches("POST .*(delivery-notes|invoices)")) {
            return multipart(path).file(new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[] {1}));
        }
        return request(HttpMethod.valueOf(method), path).param("contentType", "application/pdf")
                .contentType(MediaType.APPLICATION_JSON).content("{}");
    }

    // Une route ajoutée à un contrôleur doit l'être aussi ici et dans RoleRules.
    @Test
    void everyRouteOfTheServiceIsInTheTable() {
        Set<String> routes = new TreeSet<>();
        mappings.getHandlerMethods().forEach((info, method) -> {
            if (method.getBeanType().getName().startsWith("com.dynamika.buildwise")) {
                info.getMethodsCondition().getMethods().forEach(verb ->
                        info.getPatternValues().forEach(path -> routes.add(verb + " " + path)));
            }
        });
        assertThat(ALLOWED.keySet()).containsExactlyInAnyOrderElementsOf(routes);
    }

    @Test
    void eachRolePassesOnlyWhereItIsAllowed() throws Exception {
        for (var row : ALLOWED.entrySet()) {
            for (String role : List.of(PM, SITE, ACHATS, DIR, "ADMIN", "offline_access")) {
                int status = mvc.perform(call(row.getKey()).with(as(role))).andReturn().getResponse().getStatus();
                if (row.getValue().contains(role)) {
                    assertThat(status).as(row.getKey() + " " + role).isNotIn(401, 403, 405, 415, 500);
                } else {
                    assertThat(status).as(row.getKey() + " " + role).isEqualTo(403);
                }
            }
            // le jeton d'un super administrateur porte aussi ADMIN (rôle composé dans Keycloak)
            assertThat(mvc.perform(call(row.getKey()).with(as("SUPER_ADMIN", "ADMIN"))).andReturn().getResponse()
                    .getStatus()).as(row.getKey() + " SUPER_ADMIN").isNotIn(401, 403, 405, 415, 500);
        }
    }

    // Même format que GlobalExceptionHandler ; un jeton sans rôle est refusé ; ADMIN l'emporte sur un second rôle.
    @Test
    void theRefusalNamesWhatIsRefused() throws Exception {
        String path = "/material-orders/{id}".replace("{id}", UUID.randomUUID().toString());
        mvc.perform(put(path).with(as("EXECUTIVE"))).andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Le rôle Direction ne peut pas modifier une commande."));
        mvc.perform(get(path).with(jwt())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Votre compte n'a aucun rôle BuildWise : accès refusé."));
        mvc.perform(get(path).with(as(PM, "ADMIN"))).andExpect(status().isForbidden());
    }

    @Test
    void actuatorAndSwaggerAreNeverRefused() throws Exception {
        for (String path : List.of("/actuator/info", "/v3/api-docs", "/v3/api-docs/swagger-config", "/swagger-ui/index.html")) {
            mvc.perform(get(path)).andExpect(status().isOk());
            mvc.perform(get(path).with(as("ADMIN"))).andExpect(status().isOk());
        }
    }

    @Nested
    @TestPropertySource(properties = "buildwise.security.enabled=false")
    class SecurityOff {
        @Autowired MockMvc open;

        @Test
        void nothingIsRefused() throws Exception {
            for (String route : ALLOWED.keySet()) {
                assertThat(open.perform(call(route)).andReturn().getResponse().getStatus()).as(route).isNotIn(401, 403, 500);
            }
        }
    }
}
