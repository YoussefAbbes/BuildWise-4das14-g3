package com.dynamika.buildwise.planning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.planning.repository.PhaseRepository;
import com.dynamika.buildwise.planning.repository.TaskRepository;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

// Tourne sur H2 (mode PostgreSQL), sans PostgreSQL ni Eureka : les vraies tables sont créées par Hibernate,
// et les données de départ (SeedData) sont insérées comme en vrai.
// Chaque test crée son propre chantier ; les données de départ ne sont que lues.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlanningApplicationTests {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PhaseRepository phases;
    @Autowired TaskRepository tasks;

    static final String C1 = "c0000000-0000-0000-0000-000000000001";
    static final String C8 = "c0000000-0000-0000-0000-000000000008";   // seulement pour projectCrud
    static final String C9 = "c0000000-0000-0000-0000-000000000009";
    static final String D1 = "d0000000-0000-0000-0000-000000000001";
    static final String D2 = "d0000000-0000-0000-0000-000000000002";
    static final String D3 = "d0000000-0000-0000-0000-000000000003";
    static final String E1 = "e0000000-0000-0000-0000-000000000001";
    static final String E3 = "e0000000-0000-0000-0000-000000000003";
    static final String NOTHING = "00000000-0000-0000-0000-0000000000ff";

    static String project(String companyId, String name, String start, String end) {
        return "{\"companyId\":\"" + companyId + "\",\"name\":\"" + name + "\",\"address\":\"Tunis\","
                + "\"startDate\":\"" + start + "\",\"endDate\":\"" + end + "\"}";
    }

    static String phase(String name, int position) {
        return "{\"name\":\"" + name + "\",\"position\":" + position + "}";
    }

    static String task(String phaseId, String name) {
        return "{\"phaseId\":\"" + phaseId + "\",\"name\":\"" + name + "\",\"plannedEnd\":\"2027-03-15\","
                + "\"requiredSkill\":\"MASON\"}";
    }

    ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                       String body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    static String id(MvcResult r) throws Exception {
        return JsonPath.read(r.getResponse().getContentAsString(), "$.id");
    }

    String createProject(String companyId, String name) throws Exception {
        return id(send(post("/projects"), project(companyId, name, "2027-01-11", "2027-09-30"))
                .andExpect(status().isCreated()).andReturn());
    }

    String createPhase(String projectId, String name, int position) throws Exception {
        return id(send(post("/projects/" + projectId + "/phases"), phase(name, position))
                .andExpect(status().isCreated()).andReturn());
    }

    String createTask(String phaseId, String name) throws Exception {
        return id(send(post("/tasks"), task(phaseId, name)).andExpect(status().isCreated()).andReturn());
    }

    @Test
    void servesOpenApi() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("BuildWise - planning"))
                .andExpect(jsonPath("$.paths['/projects']").exists())
                .andExpect(jsonPath("$.paths['/projects/{id}']").exists())
                .andExpect(jsonPath("$.paths['/projects/{id}/progress']").exists())
                .andExpect(jsonPath("$.paths['/projects/{projectId}/phases']").exists())
                .andExpect(jsonPath("$.paths['/projects/{projectId}/phases/{id}']").exists())
                .andExpect(jsonPath("$.paths['/projects/{projectId}/tasks']").exists())
                .andExpect(jsonPath("$.paths['/tasks']").exists())
                .andExpect(jsonPath("$.paths['/tasks/{id}'].patch").exists())
                // la méthode de validation isDatesInOrder n'est pas un champ de l'API
                .andExpect(jsonPath("$.components.schemas.ProjectRequest.properties.datesInOrder").doesNotExist());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    // Les données de départ : les ids fixes que les autres services utilisent.
    @Test
    void seedDataIsThere() throws Exception {
        mvc.perform(get("/projects/" + D1)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Résidence Les Jasmins"))
                .andExpect(jsonPath("$.companyId").value(C1))
                .andExpect(jsonPath("$.startDate").value("2026-09-01"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        mvc.perform(get("/projects").param("companyId", C1)).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + D1 + "')]").exists())
                .andExpect(jsonPath("$[?(@.id == 'd0000000-0000-0000-0000-000000000004')]").doesNotExist());
        mvc.perform(get("/projects/" + D1 + "/phases")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Gros œuvre"))
                .andExpect(jsonPath("$[1].position").value(2));
        // ce que workforce lira : la tâche, son chantier, son statut
        mvc.perform(get("/tasks/" + E1)).andExpect(status().isOk())
                .andExpect(jsonPath("$.projectId").value(D1))
                .andExpect(jsonPath("$.phaseId").value("90000000-0000-0000-0000-000000000001"))
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.requiredSkill").value("MASON"));
        mvc.perform(get("/projects/" + D1 + "/tasks")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].id").value(E1))
                .andExpect(jsonPath("$[2].id").value(E3));
        // (100 + 40 + 0 + 0) / 4 = 35
        mvc.perform(get("/projects/" + D1 + "/progress")).andExpect(status().isOk())
                .andExpect(jsonPath("$.progress").value(35))
                .andExpect(jsonPath("$.tasks").value(4))
                .andExpect(jsonPath("$.done").value(1));
        // chantier sans tâche : 0 partout
        mvc.perform(get("/projects/" + D3 + "/progress")).andExpect(status().isOk())
                .andExpect(jsonPath("$.progress").value(0))
                .andExpect(jsonPath("$.tasks").value(0));
    }

    @Test
    void projectCrud() throws Exception {
        String id = createProject(C8, "Villa test");

        mvc.perform(get("/projects/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Villa test"))
                .andExpect(jsonPath("$.status").value("PLANNED"));   // absent du corps : PLANNED
        mvc.perform(get("/projects").param("companyId", C8)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        String withStatus = project(C8, "Villa renommée", "2027-02-01", "2027-10-31")
                .replace("}", ",\"status\":\"IN_PROGRESS\"}");
        send(put("/projects/" + id), withStatus).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        // modification sans status : celui déjà enregistré est gardé
        send(put("/projects/" + id), project(C8, "Villa finale", "2027-02-01", "2027-10-31")).andExpect(status().isOk());
        // relu dans une nouvelle transaction : la modification a bien été écrite
        mvc.perform(get("/projects/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Villa finale"))
                .andExpect(jsonPath("$.startDate").value("2027-02-01"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        send(put("/projects/" + NOTHING), project(C8, "x", "2027-02-01", "2027-10-31")).andExpect(status().isNotFound());

        mvc.perform(delete("/projects/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/projects/" + id)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("chantier introuvable : " + id));
        mvc.perform(delete("/projects/" + id)).andExpect(status().isNotFound());
        mvc.perform(get("/projects/" + NOTHING + "/progress")).andExpect(status().isNotFound());
    }

    @Test
    void invalidBodiesGive400WithTheFields() throws Exception {
        send(post("/projects"), "{\"name\":\" \"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.companyId").exists())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.address").exists())
                .andExpect(jsonPath("$.errors.startDate").exists())
                .andExpect(jsonPath("$.errors.endDate").exists());
        // la fin avant le début
        send(post("/projects"), project(C9, "À l'envers", "2027-09-30", "2027-01-11")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.datesInOrder").value("la date de fin ne peut pas précéder la date de début"));
        // statut hors de l'enum
        send(post("/projects"), project(C9, "x", "2027-01-11", "2027-09-30").replace("}", ",\"status\":\"LOST\"}"))
                .andExpect(status().isBadRequest());

        send(post("/projects/" + D2 + "/phases"), "{\"position\":0}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.position").exists());
        send(post("/tasks"), "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.phaseId").exists())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.plannedEnd").exists());
        send(patch("/tasks/" + E3), "{\"progress\":101}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.progress").exists());
        send(patch("/tasks/" + E3), "{}").andExpect(status().isBadRequest());
    }

    @Test
    void phaseCrudInsideItsProject() throws Exception {
        String a = createProject(C9, "Chantier A");
        String b = createProject(C9, "Chantier B");
        String finitions = createPhase(a, "Finitions", 2);
        String fondations = createPhase(a, "Fondations", 1);

        // triées par position, pas par ordre de création
        mvc.perform(get("/projects/" + a + "/phases")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(fondations))
                .andExpect(jsonPath("$[1].projectId").value(a));
        mvc.perform(get("/projects/" + a + "/phases/" + finitions)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Finitions"));
        // la phase existe, mais pas dans le chantier b
        mvc.perform(get("/projects/" + b + "/phases/" + finitions)).andExpect(status().isNotFound());
        mvc.perform(get("/projects/" + NOTHING + "/phases")).andExpect(status().isNotFound());
        send(post("/projects/" + NOTHING + "/phases"), phase("x", 1)).andExpect(status().isNotFound());

        send(put("/projects/" + a + "/phases/" + finitions), phase("Peinture", 3)).andExpect(status().isOk());
        mvc.perform(get("/projects/" + a + "/phases/" + finitions)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Peinture"))
                .andExpect(jsonPath("$.position").value(3));
        send(put("/projects/" + b + "/phases/" + finitions), phase("x", 1)).andExpect(status().isNotFound());

        mvc.perform(delete("/projects/" + a + "/phases/" + finitions)).andExpect(status().isNoContent());
        mvc.perform(delete("/projects/" + a + "/phases/" + finitions)).andExpect(status().isNotFound());
        assertThat(phases.existsById(UUID.fromString(finitions))).isFalse();
    }

    // La tâche : CRUD, puis l'avancement qui fixe le statut, et le refus quand elle est bloquée.
    @Test
    void taskCrudAndProgress() throws Exception {
        String projectId = createProject(C9, "Chantier tâches");
        String phaseId = createPhase(projectId, "Gros œuvre", 1);
        send(post("/tasks"), task(NOTHING, "x")).andExpect(status().isNotFound());

        String id = id(send(post("/tasks"), task(phaseId, "Monter les murs")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.projectId").value(projectId))
                .andExpect(jsonPath("$.phaseId").value(phaseId))
                .andExpect(jsonPath("$.progress").value(0))
                .andExpect(jsonPath("$.status").value("TODO"))
                .andReturn());
        String other = createTask(phaseId, "Couler la dalle");

        mvc.perform(get("/tasks").param("phaseId", phaseId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/tasks")).andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id == '" + id + "')]").exists());
        mvc.perform(get("/projects/" + projectId + "/tasks")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/projects/" + NOTHING + "/tasks")).andExpect(status().isNotFound());
        mvc.perform(get("/tasks/" + NOTHING)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("tâche introuvable : " + NOTHING));

        send(patch("/tasks/" + id), "{\"progress\":60}").andExpect(status().isOk())
                .andExpect(jsonPath("$.progress").value(60))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        send(patch("/tasks/" + other), "{\"progress\":100}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"));
        // (60 + 100) / 2 = 80
        mvc.perform(get("/projects/" + projectId + "/progress")).andExpect(status().isOk())
                .andExpect(jsonPath("$.progress").value(80))
                .andExpect(jsonPath("$.tasks").value(2))
                .andExpect(jsonPath("$.done").value(1));
        send(patch("/tasks/" + other), "{\"progress\":0}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TODO"));
        send(patch("/tasks/" + NOTHING), "{\"progress\":10}").andExpect(status().isNotFound());

        // PUT : tout se modifie, le métier absent devient null ; la tâche reste dans sa phase
        String blocked = "{\"name\":\"Monter les murs porteurs\",\"plannedEnd\":\"2027-04-01\",\"progress\":60,\"status\":\"BLOCKED\"}";
        send(put("/tasks/" + id), blocked).andExpect(status().isOk());
        mvc.perform(get("/tasks/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Monter les murs porteurs"))
                .andExpect(jsonPath("$.plannedEnd").value("2027-04-01"))
                .andExpect(jsonPath("$.status").value("BLOCKED"))
                .andExpect(jsonPath("$.requiredSkill").doesNotExist())
                .andExpect(jsonPath("$.phaseId").value(phaseId));
        send(put("/tasks/" + NOTHING), blocked).andExpect(status().isNotFound());

        // bloquée : l'avancement est refusé, et rien n'a changé
        send(patch("/tasks/" + id), "{\"progress\":70}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("tâche bloquée, avancement refusé : " + id));
        mvc.perform(get("/tasks/" + id)).andExpect(jsonPath("$.progress").value(60));

        mvc.perform(delete("/tasks/" + other)).andExpect(status().isNoContent());
        mvc.perform(delete("/tasks/" + other)).andExpect(status().isNotFound());
        assertThat(tasks.existsById(UUID.fromString(other))).isFalse();
    }

    // DELETE d'un chantier : ses phases et leurs tâches partent avec lui ; DELETE d'une phase : ses tâches.
    @Test
    void deletesCascade() throws Exception {
        String projectId = createProject(C9, "Chantier à supprimer");
        String p1 = createPhase(projectId, "Phase 1", 1);
        String p2 = createPhase(projectId, "Phase 2", 2);
        String t1 = createTask(p1, "Tâche 1");
        String t2 = createTask(p2, "Tâche 2");

        mvc.perform(delete("/projects/" + projectId + "/phases/" + p1)).andExpect(status().isNoContent());
        assertThat(tasks.existsById(UUID.fromString(t1))).isFalse();
        assertThat(tasks.existsById(UUID.fromString(t2))).isTrue();

        mvc.perform(delete("/projects/" + projectId)).andExpect(status().isNoContent());
        assertThat(phases.existsById(UUID.fromString(p2))).isFalse();
        assertThat(tasks.existsById(UUID.fromString(t2))).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from phase where project_id = ?", Integer.class,
                UUID.fromString(projectId))).isZero();
    }

    // Les réglages de la base : colonnes uuid, enums en texte, clés étrangères dans les tables.
    @Test
    void databaseSettings() throws Exception {
        String typeSql = "select data_type from information_schema.columns where lower(table_name) = ? and lower(column_name) = ?";
        assertThat(jdbc.queryForObject(typeSql, String.class, "project", "id")).isEqualTo("UUID");
        assertThat(jdbc.queryForObject(typeSql, String.class, "project", "company_id")).isEqualTo("UUID");
        assertThat(jdbc.queryForObject(typeSql, String.class, "phase", "project_id")).isEqualTo("UUID");
        assertThat(jdbc.queryForObject(typeSql, String.class, "task", "phase_id")).isEqualTo("UUID");
        assertThat(jdbc.queryForObject(typeSql, String.class, "project", "start_date")).isEqualTo("DATE");
        assertThat(jdbc.queryForObject("select status from task where id = ?", String.class, UUID.fromString(E1)))
                .isEqualTo("DONE");

        String projectId = createProject(C9, "Chantier réglages");
        // l'id renvoyé par l'API est bien la valeur UUID stockée
        assertThat(jdbc.queryForObject("select id from project where id = ?", UUID.class, UUID.fromString(projectId)))
                .isEqualTo(UUID.fromString(projectId));
        // la clé étrangère existe dans la table : une phase sans chantier est refusée par la base
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                        "insert into phase (id, project_id, name, position) values (?, ?, 'x', 1)",
                        UUID.randomUUID(), UUID.fromString(NOTHING)))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
}
