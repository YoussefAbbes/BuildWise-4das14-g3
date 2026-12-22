package com.dynamika.buildwise.evaluation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.evaluation.events.SafetyAlert;
import com.dynamika.buildwise.evaluation.events.WorkerRated;
import com.dynamika.buildwise.evaluation.service.KnownWorkerService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// Sécurité allumée, sans RabbitMQ : les écrans de l'instance sont prévenus directement. KnownWorkerService est
// simulé, MongoDB n'est pas appelé.
@SpringBootTest(properties = "buildwise.security.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveControllerTest {
    private static final UUID ALI = UUID.randomUUID(), OURS = UUID.randomUUID(), OTHERS = UUID.randomUUID();

    @Autowired
    MockMvc mvc;
    @Autowired
    ApplicationEventPublisher events;
    @MockitoBean
    KnownWorkerService known;

    private MockHttpServletResponse open(UUID company) throws Exception {
        MockHttpServletResponse screen = mvc.perform(get("/reviews/stream").with(jwt().jwt(t -> t
                        .expiresAt(Instant.now().plusSeconds(60)).claim("companyId", company.toString())
                        .claim("realm_access", Map.of("roles", List.of("PROJECT_MANAGER"))))))
                .andExpect(status().isOk()).andExpect(request().asyncStarted()).andReturn().getResponse();
        await().atMost(Duration.ofSeconds(5)).until(() -> screen.getContentAsString().contains("event:ready"));
        return screen;
    }

    @Test
    void onlyTheWorkersCompanyIsTold() throws Exception {
        when(known.companyOf(ALI)).thenReturn(Optional.of(OURS));
        MockHttpServletResponse ours = open(OURS), others = open(OTHERS);

        events.publishEvent(new WorkerRated(ALI, BigDecimal.ONE, 1));
        events.publishEvent(new SafetyAlert(UUID.randomUUID(), ALI, "Ali", OURS, UUID.randomUUID(), 1));

        await().atMost(Duration.ofSeconds(5)).until(() -> ours.getContentAsString().contains("worker.safety-alert"));
        assertThat(ours.getContentAsString()).contains("event:worker.rated", ALI.toString(), "\"mark\":1");
        assertThat(others.getContentAsString()).doesNotContain("worker.", ALI.toString());
    }

    @Test
    void rolesWithoutReviewsAreRefused() throws Exception {
        mvc.perform(get("/reviews/stream")).andExpect(status().isUnauthorized());
        mvc.perform(get("/reviews/stream").with(jwt().jwt(t -> t
                        .claim("realm_access", Map.of("roles", List.of("PURCHASING_MANAGER"))))))
                .andExpect(status().isForbidden());
    }
}
