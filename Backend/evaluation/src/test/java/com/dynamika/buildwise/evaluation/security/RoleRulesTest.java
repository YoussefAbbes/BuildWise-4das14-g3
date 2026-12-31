package com.dynamika.buildwise.evaluation.security;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

// Sécurité allumée. Tous les cas s'arrêtent avant MongoDB : refus, validation, ou workforce éteint (503).
@SpringBootTest(properties = "buildwise.security.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RoleRulesTest {
    private static final String REVIEW = """
            {"workerId":"a0000000-0000-0000-0000-000000000001","taskId":"e0000000-0000-0000-0000-000000000099",
             "projectId":"d0000000-0000-0000-0000-000000000001","score":4,"comment":"essai",
             "authorId":"f0000000-0000-0000-0000-000000000001"}""";
    private static final String CRITERIA = "/reviews/b0000000-0000-0000-0000-000000000001/criteria";

    @Autowired
    MockMvc mvc;

    private static RequestPostProcessor role(String... roles) {
        return jwt().jwt(token -> token.claim("realm_access", Map.of("roles", List.of(roles)))
                .claim("companyId", "c0000000-0000-0000-0000-000000000001"));
    }

    @Test
    void withoutTokenIs401() throws Exception {
        mvc.perform(get("/scores")).andExpect(status().isUnauthorized());
    }

    @Test
    void swaggerStaysOpen() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    @Test
    void projectManagerCannotCreateAReview() throws Exception {
        mvc.perform(post("/reviews").with(role("PROJECT_MANAGER")).contentType(MediaType.APPLICATION_JSON).content(REVIEW))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail", containsString("Chef de projet")));
    }

    @Test
    void siteManagerMayCreateAReview() throws Exception {
        // le rôle passe : la requête va jusqu'à workforce, éteint dans les tests
        mvc.perform(post("/reviews").with(role("SITE_MANAGER")).contentType(MediaType.APPLICATION_JSON).content(REVIEW))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void superAdminPassesWhereAdminIsRefused() throws Exception {
        mvc.perform(post("/reviews").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(REVIEW))
                .andExpect(status().isForbidden());
        // le rôle passe : la requête va jusqu'à workforce, éteint dans les tests
        mvc.perform(post("/reviews").with(role("SUPER_ADMIN", "ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content(REVIEW)).andExpect(status().isServiceUnavailable());
        mvc.perform(put(CRITERIA).with(role("SUPER_ADMIN", "ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"marks\":[4]}")).andExpect(status().isBadRequest());
    }

    @Test
    void purchasingAndAdminCannotReadScores() throws Exception {
        mvc.perform(get("/scores").with(role("PURCHASING_MANAGER"))).andExpect(status().isForbidden());
        mvc.perform(get("/scores").with(role("ADMIN", "SITE_MANAGER"))).andExpect(status().isForbidden());
    }

    @Test
    void tokenWithoutBuildwiseRoleIs403() throws Exception {
        mvc.perform(get("/scores").with(role("offline_access"))).andExpect(status().isForbidden());
    }

    @Test
    void otherWorkersAreNeverShownWhenWorkforceIsDown() throws Exception {
        mvc.perform(get("/scores/a0000000-0000-0000-0000-000000000001").with(role("EXECUTIVE")))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void criteriaNeedFiveWholeMarks() throws Exception {
        for (String marks : List.of("[4,4,4,4]", "[4,4,4,4,6]", "[4,4,4,4,4.5]", "[4,4,4,4,\"4\"]")) {
            mvc.perform(put(CRITERIA).with(role("SITE_MANAGER")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"marks\":" + marks + "}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.marks").exists());
        }
    }
}
