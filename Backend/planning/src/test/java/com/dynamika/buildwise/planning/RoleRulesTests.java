package com.dynamika.buildwise.planning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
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
    @Autowired JdbcTemplate jdbc;
    String project, phase;

    static RequestPostProcessor manager() { return caller("chef-projet", "PROJECT_MANAGER"); }

    static RequestPostProcessor site(String subject) { return caller(subject, "SITE_MANAGER"); }

    static String create(MockMvc mvc, String url, String body, RequestPostProcessor caller) throws Exception {
        return JsonPath.read(mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body).with(caller))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    static final String PROJECT = "{\"companyId\":\"" + COMPANY + "\",\"name\":\"Chantier\",\"address\":\"Tunis\","
            + "\"startDate\":\"2027-01-10\",\"endDate\":\"2027-06-30\"}";
    static final String PHASE = "{\"name\":\"Phase\",\"position\":1}";

    static String task(String phase) {
        return "{\"phaseId\":\"" + phase + "\",\"name\":\"Tâche\",\"plannedEnd\":\"2027-03-15\"}";
    }

    @BeforeEach
    void onePhase() throws Exception {
        project = create(mvc, "/projects", PROJECT, manager());
        phase = create(mvc, "/projects/" + project + "/phases", PHASE, manager());
    }

    String taskBy(RequestPostProcessor caller) throws Exception {
        return create(mvc, "/tasks", task(phase), caller);
    }

    ResultActions deleteTask(String task, RequestPostProcessor caller) throws Exception {
        return mvc.perform(delete("/tasks/" + task).with(caller));
    }

    // vieillit la ligne au lieu d'attendre
    void createdMinutesAgo(String task, int minutes) {
        assertThat(jdbc.update("update task_origin set created_at = ? where task_id = ?",
                Timestamp.from(Instant.now().minus(minutes, ChronoUnit.MINUTES)), UUID.fromString(task))).isEqualTo(1);
    }

    int origins(String task) {
        return jdbc.queryForObject("select count(*) from task_origin where task_id = ?", Integer.class, UUID.fromString(task));
    }

    static RequestPostProcessor caller(String subject, String... roles) {
        return jwt().jwt(t -> t.subject(subject).claim("companyId", COMPANY)
                .claim("realm_access", Map.of("roles", List.of(roles))));
    }

    // Les cinq rôles sur chaque route. Un id inconnu et un corps vide : un rôle autorisé reçoit 200, 400 ou 404,
    // jamais 403 ; un rôle refusé reçoit 403 avant toute lecture.
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "GET    | /projects                  | PM SITE ACHATS DIR",
            "GET    | /projects/{id}             | PM SITE ACHATS DIR",
            "GET    | /projects/{id}/progress    | PM SITE ACHATS DIR",
            "GET    | /projects/{id}/phases      | PM SITE ACHATS DIR",
            "GET    | /projects/{id}/phases/{id} | PM SITE ACHATS DIR",
            "GET    | /projects/{id}/tasks       | PM SITE DIR",
            "GET    | /tasks                     | PM SITE DIR",
            "GET    | /tasks/{id}                | PM SITE DIR",
            "GET    | /tasks/{id}/origin         | PM SITE",
            "POST   | /projects                  | PM",
            "PUT    | /projects/{id}             | PM",
            "DELETE | /projects/{id}             | PM",
            "POST   | /projects/{id}/phases      | PM",
            "PUT    | /projects/{id}/phases/{id} | PM",
            "DELETE | /projects/{id}/phases/{id} | PM",
            "POST   | /tasks                     | PM SITE",
            "PUT    | /tasks/{id}                | PM SITE",
            "PATCH  | /tasks/{id}                | PM SITE",
            "DELETE | /tasks/{id}                | PM SITE"})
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
    void theRefusalNamesTheRoleAndTheAction() throws Exception {
        mvc.perform(delete("/projects/" + project).with(site("s1"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Le rôle Chef de chantier ne peut pas supprimer un chantier."));
        mvc.perform(get("/projects/" + project).with(manager())).andExpect(status().isOk());
    }

    @Test
    void aSiteManagerDeletesOnlyHisOwnTaskDuring15Minutes() throws Exception {
        String fresh = taskBy(site("s1"));
        deleteTask(fresh, site("s2")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Le rôle Chef de chantier ne peut supprimer que les tâches qu'il a créées."));
        deleteTask(fresh, site("s1")).andExpect(status().isNoContent());
        assertThat(origins(fresh)).isZero();

        String almost = taskBy(site("s1"));
        createdMinutesAgo(almost, 14);
        deleteTask(almost, site("s1")).andExpect(status().isNoContent());

        String old = taskBy(site("s1"));
        createdMinutesAgo(old, 16);
        deleteTask(old, site("s1")).andExpect(status().isForbidden()).andExpect(jsonPath("$.detail").value(
                "Le rôle Chef de chantier ne peut pas supprimer une tâche plus de 15 minutes après sa création."));
        mvc.perform(get("/tasks/" + old).with(site("s1"))).andExpect(status().isOk());

        // sans ligne d'origine (créée avant cette règle) : le chef de projet seulement
        String unknown = taskBy(site("s1"));
        jdbc.update("delete from task_origin where task_id = ?", UUID.fromString(unknown));
        deleteTask(unknown, site("s1")).andExpect(status().isForbidden());
        deleteTask(unknown, manager()).andExpect(status().isNoContent());
    }

    @Test
    void aProjectManagerDeletesAnyTask() throws Exception {
        String old = taskBy(site("s1"));
        createdMinutesAgo(old, 60);
        deleteTask(old, manager()).andExpect(status().isNoContent());
        assertThat(origins(old)).isZero();
        String another = taskBy(site("s1"));
        createdMinutesAgo(another, 60);
        deleteTask(another, caller("sa", "SUPER_ADMIN", "ADMIN")).andExpect(status().isNoContent());
        // la base supprime l'origine quand la tâche part avec sa phase ou son chantier
        String withPhase = taskBy(site("s1"));
        mvc.perform(delete("/projects/" + project + "/phases/" + phase).with(manager())).andExpect(status().isNoContent());
        assertThat(origins(withPhase)).isZero();
    }

    @Test
    void theOriginTellsWhoAndWhen() throws Exception {
        String task = taskBy(site("s1"));
        String body = mvc.perform(get("/tasks/" + task + "/origin").with(manager())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$.taskId").value(task))
                .andExpect(jsonPath("$.createdBy").value("s1"))
                .andReturn().getResponse().getContentAsString();
        assertThat(Instant.parse(JsonPath.<String>read(body, "$.createdAt")))
                .isCloseTo(Instant.now(), within(1, ChronoUnit.MINUTES));

        // tâche d'une autre entreprise, tâche sans ligne : 404
        RequestPostProcessor elsewhere = jwt().jwt(t -> t.claim("companyId", UUID.randomUUID().toString())
                .claim("realm_access", Map.of("roles", List.of("SITE_MANAGER"))));
        mvc.perform(get("/tasks/" + task + "/origin").with(elsewhere)).andExpect(status().isNotFound());
        jdbc.update("delete from task_origin where task_id = ?", UUID.fromString(task));
        mvc.perform(get("/tasks/" + task + "/origin").with(manager())).andExpect(status().isNotFound());
    }

    @Nested
    @TestPropertySource(properties = "buildwise.security.enabled=false")
    class SecurityOff {
        @Autowired MockMvc open;

        @Test
        void nothingIsRefused() throws Exception {
            RequestPostProcessor nobody = r -> r;
            String project = create(open, "/projects", PROJECT, nobody);
            String phase = create(open, "/projects/" + project + "/phases", PHASE, nobody);
            String task = create(open, "/tasks", task(phase), nobody);
            open.perform(get("/tasks/" + task + "/origin")).andExpect(status().isNotFound());   // rien n'est noté
            open.perform(delete("/tasks/" + task)).andExpect(status().isNoContent());
            open.perform(delete("/projects/" + project)).andExpect(status().isNoContent());
        }
    }
}
