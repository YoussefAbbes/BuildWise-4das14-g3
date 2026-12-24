package com.dynamika.buildwise.planning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.planning.service.IProjectService;
import com.dynamika.buildwise.planning.service.ITaskService;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

// Chaque entreprise ne voit que ses chantiers, phases et tâches. Sécurité allumée, sur H2.
// Sécurité éteinte (tout le monde voit tout) : PlanningApplicationTests.
@SpringBootTest(properties = "buildwise.security.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CompanyScopeTests {

    static final String A = "c0000000-0000-0000-0000-00000000000a";
    static final String B = "c0000000-0000-0000-0000-00000000000b";

    @Autowired MockMvc mvc;
    @Autowired IProjectService projects;
    @Autowired ITaskService tasks;
    String projectA, phaseA, taskA, projectB, phaseB, taskB;

    static RequestPostProcessor caller(String companyId, String role) {
        return jwt().jwt(t -> t.claim("companyId", companyId).claim("realm_access", Map.of("roles", List.of(role))));
    }

    static RequestPostProcessor managerOf(String companyId) { return caller(companyId, "PROJECT_MANAGER"); }

    static RequestPostProcessor managerOfA() { return managerOf(A); }

    static RequestPostProcessor admin() { return caller(A, "ADMIN"); }

    static String project(String companyId) {
        return "{\"companyId\":\"" + companyId + "\",\"name\":\"Chantier\",\"address\":\"Tunis\","
                + "\"startDate\":\"2027-01-10\",\"endDate\":\"2027-06-30\"}";
    }

    static String task(String phaseId) {
        return "{\"phaseId\":\"" + phaseId + "\",\"name\":\"Tâche\",\"plannedEnd\":\"2027-03-15\"}";
    }

    static final String PHASE = "{\"name\":\"Phase\",\"position\":1}";
    static final String TASK_UPDATE = "{\"name\":\"T\",\"plannedEnd\":\"2027-03-15\",\"progress\":0,\"status\":\"TODO\"}";

    static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    String create(String url, String body, String companyId) throws Exception {
        return JsonPath.read(mvc.perform(json(post(url), body).with(managerOf(companyId))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    @BeforeEach
    void oneProjectPerCompany() throws Exception {
        projectA = create("/projects", project(A), A);
        phaseA = create("/projects/" + projectA + "/phases", PHASE, A);
        taskA = create("/tasks", task(phaseA), A);
        projectB = create("/projects", project(B), B);
        phaseB = create("/projects/" + projectB + "/phases", PHASE, B);
        taskB = create("/tasks", task(phaseB), B);
    }

    @Test
    void listsOnlyTheRowsOfTheCallersCompany() throws Exception {
        mvc.perform(get("/projects").with(managerOfA())).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(projectA)))
                .andExpect(jsonPath("$[*].companyId", everyItem(is(A))));
        // l'entreprise du jeton passe avant celle du paramètre
        mvc.perform(get("/projects").param("companyId", B).with(managerOfA())).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].companyId", everyItem(is(A))));
        mvc.perform(get("/tasks").with(managerOfA())).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(taskA)))
                .andExpect(jsonPath("$[*].id", not(hasItem(taskB))))
                .andExpect(jsonPath("$[*].id", not(hasItem("e0000000-0000-0000-0000-000000000001"))));
        mvc.perform(get("/tasks").param("phaseId", phaseA).with(managerOfA()))
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/tasks").param("phaseId", phaseB).with(managerOfA())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void anotherCompanysRowsAnswer404AndStay() throws Exception {
        String phasesB = "/projects/" + projectB + "/phases";
        for (MockHttpServletRequestBuilder request : List.of(
                get("/projects/" + projectB), json(put("/projects/" + projectB), project(A)), delete("/projects/" + projectB),
                get("/projects/" + projectB + "/progress"), get("/projects/" + projectB + "/tasks"),
                get(phasesB), json(post(phasesB), PHASE), get(phasesB + "/" + phaseB),
                json(put(phasesB + "/" + phaseB), PHASE), delete(phasesB + "/" + phaseB),
                // la phase de B, demandée à travers le chantier de A
                get("/projects/" + projectA + "/phases/" + phaseB),
                get("/tasks/" + taskB), json(put("/tasks/" + taskB), TASK_UPDATE),
                json(patch("/tasks/" + taskB), "{\"progress\":50}"), delete("/tasks/" + taskB),
                json(post("/tasks"), task(phaseB)),
                // ni créer un chantier chez B, ni lui donner le sien
                json(post("/projects"), project(B)), json(put("/projects/" + projectA), project(B)))) {
            mvc.perform(request.with(managerOfA())).andExpect(status().isNotFound());
        }
        mvc.perform(get("/tasks/" + taskB).with(managerOfA()))
                .andExpect(jsonPath("$.detail").value("tâche introuvable : " + taskB));
        mvc.perform(get("/tasks/" + taskB).with(managerOf(B))).andExpect(status().isOk())
                .andExpect(jsonPath("$.progress").value(0));
        mvc.perform(get("/projects/" + projectA).with(managerOfA())).andExpect(jsonPath("$.companyId").value(A));
    }

    @Test
    void theCallersOwnRowsWorkAsBefore() throws Exception {
        String phases = "/projects/" + projectA + "/phases";
        mvc.perform(get("/projects/" + projectA).with(managerOfA())).andExpect(status().isOk());
        mvc.perform(json(put("/projects/" + projectA), project(A)).with(managerOfA())).andExpect(status().isOk());
        mvc.perform(get("/projects/" + projectA + "/progress").with(managerOfA())).andExpect(status().isOk());
        mvc.perform(get("/projects/" + projectA + "/tasks").with(managerOfA())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(json(post(phases), PHASE).with(managerOfA())).andExpect(status().isCreated());
        mvc.perform(json(post("/tasks"), task(phaseA)).with(managerOfA())).andExpect(status().isCreated());
        mvc.perform(json(patch("/tasks/" + taskA), "{\"progress\":50}").with(managerOfA())).andExpect(status().isOk());
        mvc.perform(delete("/tasks/" + taskA).with(managerOfA())).andExpect(status().isNoContent());
        mvc.perform(delete(phases + "/" + phaseA).with(managerOfA())).andExpect(status().isNoContent());
        mvc.perform(delete("/projects/" + projectA).with(managerOfA())).andExpect(status().isNoContent());
        mvc.perform(json(post("/projects"), project(A)).with(managerOfA())).andExpect(status().isCreated());
    }

    // Un jeton sans companyId voit tout ; un companyId illisible ne voit rien. ADMIN : refusé par RoleRules.
    @Test
    void aTokenWithoutCompanySeesEverything() throws Exception {
        RequestPostProcessor caller = jwt().jwt(t -> t.claim("realm_access", Map.of("roles", List.of("PROJECT_MANAGER"))));
        mvc.perform(get("/projects").with(caller)).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItems(projectA, projectB)));
        mvc.perform(get("/tasks").with(caller)).andExpect(jsonPath("$[*].id", hasItems(taskA, taskB)));
        mvc.perform(get("/projects").param("companyId", B).with(caller))
                .andExpect(jsonPath("$[*].companyId", everyItem(is(B))));
        mvc.perform(get("/projects").with(admin())).andExpect(status().isForbidden());
        mvc.perform(get("/projects").with(caller("pas-un-uuid", "SITE_MANAGER"))).andExpect(status().isForbidden());
    }

    // Aucun jeton dans le thread : le cas de la sécurité éteinte et des événements RabbitMQ.
    @Test
    void withoutAuthenticationNothingIsFiltered() {
        assertThat(projects.findAll(null)).extracting(p -> p.id().toString()).contains(projectA, projectB);
        assertThat(tasks.findAll(null)).extracting(t -> t.id().toString()).contains(taskA, taskB);
    }
}
