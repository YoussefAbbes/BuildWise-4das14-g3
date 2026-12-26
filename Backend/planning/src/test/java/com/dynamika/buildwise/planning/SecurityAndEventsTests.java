package com.dynamika.buildwise.planning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.planning.enums.ProjectStatus;
import com.dynamika.buildwise.planning.events.ProjectUpserted;
import com.dynamika.buildwise.planning.events.TaskDelayed;
import com.dynamika.buildwise.planning.events.TaskDeleted;
import java.util.List;
import java.util.Map;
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

// Les deux interrupteurs allumés (PlanningApplicationTests couvre le cas par défaut : éteints).
// RabbitTemplate simulé : aucun RabbitMQ nécessaire.
@SpringBootTest(properties = {"buildwise.security.enabled=true", "buildwise.events.enabled=true"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAndEventsTests {

    @Autowired MockMvc mvc;
    @MockitoBean RabbitTemplate rabbit;

    static final String BODY = "{\"companyId\":\"c0000000-0000-0000-0000-000000000007\",\"name\":\"Chantier Evenement\","
            + "\"address\":\"Tunis\",\"startDate\":\"2027-01-10\",\"endDate\":\"2027-06-30\"}";

    // Depuis RoleRules, un jeton sans rôle est refusé.
    static RequestPostProcessor as(String role) {
        return jwt().jwt(t -> t.claim("realm_access", Map.of("roles", List.of(role))));
    }

    @Test
    void withoutATokenOnlyHealthAndSwaggerAnswer() throws Exception {
        mvc.perform(get("/projects")).andExpect(status().isUnauthorized());
        mvc.perform(post("/projects").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/projects").header("Authorization", "Bearer pas-un-jeton")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearer.scheme").value("bearer"));
    }

    @Test
    void withATokenTheRequestPassesAndTheEventLeavesAfterTheCommit() throws Exception {
        mvc.perform(get("/projects").with(as("PROJECT_MANAGER"))).andExpect(status().isOk());
        mvc.perform(post("/projects").with(as("PROJECT_MANAGER")).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(rabbit).convertAndSend(eq("buildwise.events"), eq("project.upserted"), event.capture(),
                any(MessagePostProcessor.class));
        ProjectUpserted sent = (ProjectUpserted) event.getValue();
        assertThat(sent.projectId()).isNotNull();
        assertThat(sent.name()).isEqualTo("Chantier Evenement");
        assertThat(sent.status()).isEqualTo(ProjectStatus.PLANNED);
        assertThat(sent.companyId()).hasToString("c0000000-0000-0000-0000-000000000007");
    }

    // Tâche 5 du jeu d'exemple : fin prévue le 2026-12-05, toujours en cours. La modifier annonce son retard.
    @Test
    void touchingALateTaskAnnouncesTheDelay() throws Exception {
        String late = "e0000000-0000-0000-0000-000000000005";
        mvc.perform(patch("/tasks/" + late).with(as("PROJECT_MANAGER")).contentType(MediaType.APPLICATION_JSON).content("{\"progress\":30}"))
                .andExpect(status().isOk());

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(rabbit).convertAndSend(eq("buildwise.events"), eq("task.delayed"), event.capture(),
                any(MessagePostProcessor.class));
        TaskDelayed sent = (TaskDelayed) event.getValue();
        assertThat(sent.taskId()).hasToString(late);
        assertThat(sent.projectId()).hasToString("d0000000-0000-0000-0000-000000000002");
        assertThat(sent.daysLate()).isPositive();

        // une tâche terminée n'est pas en retard, même après sa date
        mvc.perform(patch("/tasks/" + late).with(as("PROJECT_MANAGER")).contentType(MediaType.APPLICATION_JSON).content("{\"progress\":100}"))
                .andExpect(status().isOk());
        verify(rabbit, times(1)).convertAndSend(eq("buildwise.events"), eq("task.delayed"), any(Object.class),
                any(MessagePostProcessor.class));
    }

    // Un chantier ne se termine pas avec du travail en cours ; supprimé, il annonce aussi chacune de ses tâches.
    @Test
    void aSiteWithOpenTasksCannotBeFinishedAndItsDeletionNamesItsTasks() throws Exception {
        String site = id(mvc.perform(post("/projects").with(as("PROJECT_MANAGER")).contentType(MediaType.APPLICATION_JSON)
                .content(BODY)).andReturn());
        String phase = id(mvc.perform(post("/projects/" + site + "/phases").with(as("PROJECT_MANAGER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Gros oeuvre\",\"position\":1}")).andReturn());
        String task = id(mvc.perform(post("/tasks").with(as("PROJECT_MANAGER")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"phaseId\":\"" + phase + "\",\"name\":\"Coffrage\",\"plannedEnd\":\"2027-01-10\",\"requiredSkill\":\"MASON\"}")).andReturn());
        String done = BODY.replaceFirst("\\}\\s*$", ",\"status\":\"DONE\"}");
        mvc.perform(put("/projects/" + site).with(as("PROJECT_MANAGER")).contentType(MediaType.APPLICATION_JSON).content(done))
                .andExpect(status().isConflict());
        mvc.perform(patch("/tasks/" + task).with(as("PROJECT_MANAGER")).contentType(MediaType.APPLICATION_JSON).content("{\"progress\":100}"))
                .andExpect(status().isOk());
        mvc.perform(put("/projects/" + site).with(as("PROJECT_MANAGER")).contentType(MediaType.APPLICATION_JSON).content(done))
                .andExpect(status().isOk());

        mvc.perform(delete("/projects/" + site).with(as("PROJECT_MANAGER"))).andExpect(status().isNoContent());
        verify(rabbit).convertAndSend(eq("buildwise.events"), eq("task.deleted"),
                eq((Object) new TaskDeleted(java.util.UUID.fromString(task))), any(MessagePostProcessor.class));
    }

    private static String id(org.springframework.test.web.servlet.MvcResult created) throws Exception {
        return com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");
    }

    // RabbitMQ éteint : le chantier est quand même créé, l'événement est seulement perdu.
    @Test
    void aBrokerFailureDoesNotFailTheRequest() throws Exception {
        doThrow(new AmqpConnectException(new java.net.ConnectException("Connection refused")))
                .when(rabbit).convertAndSend(any(String.class), any(String.class), any(Object.class),
                        any(MessagePostProcessor.class));
        mvc.perform(post("/projects").with(as("PROJECT_MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("Chantier Evenement", "Chantier Sans Rabbit")))
                .andExpect(status().isCreated());
        mvc.perform(get("/projects").with(as("PROJECT_MANAGER")).param("companyId", "c0000000-0000-0000-0000-000000000007"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'Chantier Sans Rabbit')]").exists());
    }
}
