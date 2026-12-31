package com.dynamika.buildwise.workforce;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "buildwise.security.enabled=true",
        "buildwise.events.enabled=false",
        "buildwise.sync.enabled=false",
        "eureka.client.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class KeycloakEnabledTests {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void protectedEndpointRejectsRequestsWithoutToken() throws Exception {
        mockMvc.perform(get("/workers")).andExpect(status().isUnauthorized());
    }

    @Test
    void healthEndpointRemainsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void acceptsAValidJwt() throws Exception {
        mockMvc.perform(get("/workers").with(jwt().jwt(token -> token.claim("realm_access",
                        java.util.Map.of("roles", java.util.List.of("PROJECT_MANAGER")))
                .claim("companyId", "c0000000-0000-0000-0000-000000000001"))))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsJwtWithoutBuildwiseRole() throws Exception {
        mockMvc.perform(get("/workers").with(jwt())).andExpect(status().isForbidden());
    }

    @Test
    void rejectsJwtWithoutCompany() throws Exception {
        mockMvc.perform(get("/workers").with(jwt().jwt(token -> token.claim("realm_access",
                        java.util.Map.of("roles", java.util.List.of("PROJECT_MANAGER"))))))
                .andExpect(status().isForbidden());
    }

    @Test
    void siteManagerCannotCreateWorkers() throws Exception {
        mockMvc.perform(post("/workers").with(jwt().jwt(token -> token.claim("realm_access",
                        java.util.Map.of("roles", java.util.List.of("SITE_MANAGER")))
                .claim("companyId", "c0000000-0000-0000-0000-000000000001"))))
                .andExpect(status().isForbidden());
    }

    // Un corps vide : le rôle accepté reçoit 400, le rôle refusé 403.
    @Test
    void superAdminPassesWhereAdminIsRefused() throws Exception {
        for (String url : java.util.List.of("/workers", "/assignments", "/timesheets")) {
            mockMvc.perform(post(url).contentType("application/json").content("{}").with(roles("ADMIN")))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post(url).contentType("application/json").content("{}").with(roles("SUPER_ADMIN", "ADMIN")))
                    .andExpect(status().isBadRequest());
        }
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor roles(String... roles) {
        return jwt().jwt(token -> token.claim("realm_access", java.util.Map.of("roles", java.util.List.of(roles)))
                .claim("companyId", "c0000000-0000-0000-0000-000000000001"));
    }

    @Test
    void siteManagerCanSubmitSafetyInspection() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "site.gif", "image/gif", new byte[] {1});
        mockMvc.perform(multipart("/workers/safety-inspections/analyze").file(file)
                        .with(jwt().jwt(token -> token.claim("realm_access",
                                        java.util.Map.of("roles", java.util.List.of("SITE_MANAGER")))
                                .claim("companyId", "c0000000-0000-0000-0000-000000000001"))))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void purchasingManagerCannotSubmitSafetyInspection() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "site.gif", "image/gif", new byte[] {1});
        mockMvc.perform(multipart("/workers/safety-inspections/analyze").file(file)
                        .with(jwt().jwt(token -> token.claim("realm_access",
                                        java.util.Map.of("roles", java.util.List.of("PURCHASING_MANAGER")))
                                .claim("companyId", "c0000000-0000-0000-0000-000000000001"))))
                .andExpect(status().isForbidden());
    }
}
