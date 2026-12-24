package com.dynamika.buildwise.budget;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.budget.enums.CostSource;
import com.dynamika.buildwise.budget.model.CostEntry;
import com.dynamika.buildwise.budget.repository.BudgetLineRepository;
import com.dynamika.buildwise.budget.repository.CostEntryRepository;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

// Tourne sur H2 (mode PostgreSQL), sans PostgreSQL, Redis ni Floci : les vraies tables sont créées par Hibernate.
// Chaque test travaille sur son propre chantier, pour que les sommes ne se mélangent pas.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BudgetApplicationTests {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired BudgetLineRepository lines;
    @Autowired CostEntryRepository costs;

    static final UUID D1 = UUID.fromString("d0000000-0000-0000-0000-000000000001");
    static final UUID D2 = UUID.fromString("d0000000-0000-0000-0000-000000000002");
    static final UUID D3 = UUID.fromString("d0000000-0000-0000-0000-000000000003");
    static final UUID D4 = UUID.fromString("d0000000-0000-0000-0000-000000000004");
    static final UUID D5 = UUID.fromString("d0000000-0000-0000-0000-000000000005");
    static final UUID NOTHING = UUID.fromString("00000000-0000-0000-0000-0000000000ff");

    static String line(UUID projectId, String category, String amount) {
        return "{\"projectId\":\"" + projectId + "\",\"category\":\"" + category + "\",\"amount\":" + amount + "}";
    }

    static String cost(String source, String amount, UUID eventId, String occurredAt) {
        return "{\"source\":\"" + source + "\",\"amount\":" + amount
                + (eventId == null ? "" : ",\"eventId\":\"" + eventId + "\"")
                + (occurredAt == null ? "" : ",\"occurredAt\":\"" + occurredAt + "\"") + "}";
    }

    ResultActions postJson(String url, String body) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    ResultActions putJson(String url, String body) throws Exception {
        return mvc.perform(put(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    static String read(MvcResult r, String path) throws Exception {
        return String.valueOf((Object) JsonPath.read(r.getResponse().getContentAsString(), path));
    }

    // L'argent comparé en BigDecimal : 0.1 + 0.2 doit faire 0.30, pas 0.30000000000000004.
    static void assertMoney(MvcResult r, String path, String expected) throws Exception {
        assertThat(new BigDecimal(read(r, path))).isEqualByComparingTo(expected);
    }

    String createLine(UUID projectId, String category, String amount) throws Exception {
        return read(postJson("/budget-lines", line(projectId, category, amount))
                .andExpect(status().isCreated()).andReturn(), "$.id");
    }

    String createCost(String lineId, String body) throws Exception {
        return read(postJson("/budget-lines/" + lineId + "/costs", body)
                .andExpect(status().isCreated()).andReturn(), "$.id");
    }

    @Test
    void servesOpenApi() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("BuildWise - budget"))
                .andExpect(jsonPath("$.paths['/budget-lines']").exists())
                .andExpect(jsonPath("$.paths['/budget-lines/{id}']").exists())
                .andExpect(jsonPath("$.paths['/budget-lines/{lineId}/costs']").exists())
                .andExpect(jsonPath("$.paths['/budget-lines/{lineId}/costs/{id}']").exists())
                .andExpect(jsonPath("$.paths['/projects/{id}/budget']").exists())
                .andExpect(jsonPath("$.paths['/projects/{id}/costs']").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void budgetLineCrud() throws Exception {
        String id = createLine(D2, "MATERIALS", "15000.00");

        mvc.perform(get("/budget-lines/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.projectId").value(D2.toString()))
                .andExpect(jsonPath("$.category").value("MATERIALS"))
                .andExpect(jsonPath("$.amount").value(15000.00));
        mvc.perform(get("/budget-lines").param("projectId", D2.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
        mvc.perform(get("/budget-lines")).andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id == '" + id + "')]").exists());

        putJson("/budget-lines/" + id, line(D2, "LABOR", "9000.50")).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.category").value("LABOR"));
        // relu dans une nouvelle transaction : la modification a bien été écrite
        mvc.perform(get("/budget-lines/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("LABOR"))
                .andExpect(jsonPath("$.amount").value(9000.50));
        putJson("/budget-lines/" + NOTHING, line(D2, "LABOR", "1")).andExpect(status().isNotFound());

        mvc.perform(delete("/budget-lines/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/budget-lines/" + id)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("ligne de budget introuvable : " + id));
        mvc.perform(delete("/budget-lines/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void invalidBodiesGive400WithTheFields() throws Exception {
        postJson("/budget-lines", "{\"amount\":-5}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.projectId").exists())
                .andExpect(jsonPath("$.errors.category").exists())
                .andExpect(jsonPath("$.errors.amount").exists());
        // plus de 2 décimales : NUMERIC(14,2) arrondirait en silence
        postJson("/budget-lines", line(D1, "OTHER", "10.555")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists());
        // catégorie hors de l'enum
        postJson("/budget-lines", line(D1, "ROOF", "10")).andExpect(status().isBadRequest());

        String lineId = createLine(D1, "OTHER", "100");
        postJson("/budget-lines/" + lineId + "/costs", "{\"amount\":0}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.source").exists())
                .andExpect(jsonPath("$.errors.amount").exists());
        postJson("/budget-lines/" + lineId + "/costs", cost("ROBOT", "1", null, null)).andExpect(status().isBadRequest());
    }

    // Deux lignes, des coûts : total, spent et remaining exacts, calculés par la base.
    @Test
    void costEntriesAndProjectBudget() throws Exception {
        String a = createLine(D3, "MATERIALS", "1234.56");
        String b = createLine(D3, "LABOR", "0.44");

        String c1 = createCost(a, cost("MATERIAL", "0.10", null, "2026-12-01T08:00:00Z"));
        MvcResult created = postJson("/budget-lines/" + a + "/costs", cost("MANUAL", "0.50", null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.budgetLineId").value(a))
                .andExpect(jsonPath("$.source").value("MANUAL"))
                .andExpect(jsonPath("$.eventId").doesNotExist())
                .andExpect(jsonPath("$.occurredAt").isNotEmpty())   // absent : maintenant
                .andReturn();
        String c2 = read(created, "$.id");

        mvc.perform(get("/budget-lines/" + a + "/costs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/budget-lines/" + a + "/costs/" + c1)).andExpect(status().isOk())
                .andExpect(jsonPath("$.budgetLineId").value(a))
                .andExpect(jsonPath("$.occurredAt").value("2026-12-01T08:00:00Z"));
        // le coût existe, mais pas dans la ligne b
        mvc.perform(get("/budget-lines/" + b + "/costs/" + c1)).andExpect(status().isNotFound());
        mvc.perform(get("/budget-lines/" + a + "/costs/" + NOTHING)).andExpect(status().isNotFound());
        mvc.perform(get("/budget-lines/" + NOTHING + "/costs")).andExpect(status().isNotFound());
        postJson("/budget-lines/" + NOTHING + "/costs", cost("MANUAL", "1", null, null)).andExpect(status().isNotFound());

        // modification : sans occurredAt, la date d'origine est gardée
        putJson("/budget-lines/" + a + "/costs/" + c1, cost("MATERIAL", "0.20", null, null)).andExpect(status().isOk());
        mvc.perform(get("/budget-lines/" + a + "/costs/" + c1)).andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(0.20))
                .andExpect(jsonPath("$.occurredAt").value("2026-12-01T08:00:00Z"));
        putJson("/budget-lines/" + b + "/costs/" + c1, cost("MATERIAL", "0.20", null, null)).andExpect(status().isNotFound());
        putJson("/budget-lines/" + a + "/costs/" + c2, cost("MANUAL", "0.10", null, null)).andExpect(status().isOk());

        // total = 1234.56 + 0.44 ; spent = 0.20 + 0.10 ; remaining = total - spent
        MvcResult budget = mvc.perform(get("/projects/" + D3 + "/budget")).andExpect(status().isOk())
                .andExpect(jsonPath("$.projectId").value(D3.toString())).andReturn();
        assertMoney(budget, "$.total", "1235.00");
        assertMoney(budget, "$.spent", "0.30");
        assertMoney(budget, "$.remaining", "1234.70");

        mvc.perform(get("/projects/" + D3 + "/costs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].budgetLineId").value(a));

        mvc.perform(delete("/budget-lines/" + a + "/costs/" + c2)).andExpect(status().isNoContent());
        mvc.perform(delete("/budget-lines/" + a + "/costs/" + c2)).andExpect(status().isNotFound());
        assertThat(costs.existsById(UUID.fromString(c2))).isFalse();
        assertMoney(mvc.perform(get("/projects/" + D3 + "/budget")).andReturn(), "$.spent", "0.20");

        // chantier sans ligne ni coût : 0 partout
        MvcResult empty = mvc.perform(get("/projects/" + D5 + "/budget")).andExpect(status().isOk()).andReturn();
        assertMoney(empty, "$.total", "0");
        assertMoney(empty, "$.spent", "0");
        assertMoney(empty, "$.remaining", "0");
        mvc.perform(get("/projects/" + D5 + "/costs")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    // Un événement ne compte qu'une fois : eventId réutilisé = 409 ; plusieurs coûts sans eventId restent permis.
    @Test
    void reusedEventIdGives409() throws Exception {
        UUID event = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        String a = createLine(D4, "EQUIPMENT", "500");
        String b = createLine(D4, "SUBCONTRACTING", "500");

        String first = createCost(a, cost("LABOR", "10", event, null));
        postJson("/budget-lines/" + a + "/costs", cost("LABOR", "10", event, null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("eventId déjà utilisé : " + event));
        postJson("/budget-lines/" + b + "/costs", cost("LABOR", "10", event, null)).andExpect(status().isConflict());

        createCost(b, cost("MANUAL", "1", null, null));
        String second = createCost(b, cost("MANUAL", "1", other, null));
        putJson("/budget-lines/" + b + "/costs/" + second, cost("MANUAL", "1", event, null)).andExpect(status().isConflict());
        // garder son propre eventId n'est pas un conflit
        putJson("/budget-lines/" + a + "/costs/" + first, cost("LABOR", "12", event, null)).andExpect(status().isOk());
    }

    // DELETE d'une ligne : ses coûts partent avec elle (cascade + orphanRemoval).
    @Test
    void deletingALineDeletesItsCosts() throws Exception {
        String lineId = createLine(D1, "MATERIALS", "800");
        String c1 = createCost(lineId, cost("MATERIAL", "100", null, null));
        String c2 = createCost(lineId, cost("MATERIAL", "50", UUID.randomUUID(), null));

        mvc.perform(delete("/budget-lines/" + lineId)).andExpect(status().isNoContent());
        assertThat(costs.existsById(UUID.fromString(c1))).isFalse();
        assertThat(costs.existsById(UUID.fromString(c2))).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from cost_entry where budget_line_id = ?", Integer.class,
                UUID.fromString(lineId))).isZero();
        mvc.perform(get("/budget-lines/" + lineId + "/costs")).andExpect(status().isNotFound());
    }

    // Les réglages de la base : colonnes uuid, NUMERIC(14,2), eventId unique dans la table elle-même.
    @Test
    void databaseSettings() throws Exception {
        String lineId = createLine(D1, "OTHER", "42.42");
        createCost(lineId, cost("MANUAL", "1", null, null));

        String typeSql = "select data_type from information_schema.columns where lower(table_name) = ? and lower(column_name) = ?";
        assertThat(jdbc.queryForObject(typeSql, String.class, "budget_line", "id")).isEqualTo("UUID");
        assertThat(jdbc.queryForObject(typeSql, String.class, "budget_line", "project_id")).isEqualTo("UUID");
        assertThat(jdbc.queryForObject(typeSql, String.class, "cost_entry", "id")).isEqualTo("UUID");
        assertThat(jdbc.queryForObject(typeSql, String.class, "cost_entry", "budget_line_id")).isEqualTo("UUID");
        assertThat(jdbc.queryForObject(typeSql, String.class, "cost_entry", "event_id")).isEqualTo("UUID");

        Map<String, Object> amount = jdbc.queryForMap("select data_type, numeric_precision, numeric_scale "
                + "from information_schema.columns where lower(table_name) = 'budget_line' and lower(column_name) = 'amount'");
        assertThat(amount.get("DATA_TYPE")).isEqualTo("NUMERIC");
        assertThat(((Number) amount.get("NUMERIC_PRECISION")).intValue()).isEqualTo(14);
        assertThat(((Number) amount.get("NUMERIC_SCALE")).intValue()).isEqualTo(2);
        assertThat(jdbc.queryForObject("select category from budget_line where id = ?", String.class,
                UUID.fromString(lineId))).isEqualTo("OTHER");

        // l'id renvoyé par l'API est bien la valeur UUID stockée
        assertThat(jdbc.queryForObject("select id from budget_line where id = ?", UUID.class, UUID.fromString(lineId)))
                .isEqualTo(UUID.fromString(lineId));

        // la contrainte unique existe dans la table, pas seulement dans le service
        UUID event = UUID.randomUUID();
        costs.saveAndFlush(entry(lineId, event));
        assertThatThrownBy(() -> costs.saveAndFlush(entry(lineId, event)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    CostEntry entry(String lineId, UUID eventId) {
        CostEntry c = new CostEntry();
        c.setSource(CostSource.MANUAL);
        c.setAmount(BigDecimal.ONE);
        c.setEventId(eventId);
        c.setOccurredAt(Instant.now());
        c.setBudgetLine(lines.findById(UUID.fromString(lineId)).orElseThrow());
        return c;
    }
}
