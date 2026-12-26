package com.dynamika.buildwise.budget;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.budget.enums.Category;
import com.dynamika.buildwise.budget.enums.CostSource;
import com.dynamika.buildwise.budget.events.BudgetEventListener;
import com.dynamika.buildwise.budget.events.HoursLogged;
import com.dynamika.buildwise.budget.files.FileStorageService;
import com.dynamika.buildwise.budget.model.BudgetLine;
import com.dynamika.buildwise.budget.model.CostEntry;
import com.dynamika.buildwise.budget.repository.BudgetLineRepository;
import com.dynamika.buildwise.budget.repository.CostEntryRepository;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

// Le filtre par entreprise (CompanyScope et ses décorateurs) contre un faux planning, sur H2.
// Chantier A : entreprise CA. Chantier B : une autre entreprise.
@SpringBootTest(properties = {"buildwise.security.enabled=true", "buildwise.sync.enabled=true",
        "buildwise.events.enabled=true", "spring.rabbitmq.listener.simple.auto-startup=false",
        "resilience4j.circuitbreaker.configs.default.minimum-number-of-calls=100"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CompanyScopeTests {

    static final UUID CA = UUID.fromString("c0000000-0000-0000-0000-00000000000a");
    static final UUID DOWN = UUID.fromString("c0000000-0000-0000-0000-000000000500");
    static final UUID A = UUID.fromString("e3000000-0000-0000-0000-00000000000a");
    static final UUID B = UUID.fromString("e3000000-0000-0000-0000-00000000000b");
    static final String COST_BODY = "{\"source\":\"LABOR\",\"amount\":10.00}";

    static HttpServer planning;
    static final AtomicInteger calls = new AtomicInteger();

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        planning = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        planning.createContext("/projects", ex -> {
            calls.incrementAndGet();
            String uri = ex.getRequestURI().toString();
            int code = uri.equals("/projects?companyId=" + CA) ? 200 : uri.contains(DOWN.toString()) ? 500 : 404;
            byte[] body = (code == 200 ? "[{\"id\":\"" + A + "\",\"companyId\":\"" + CA + "\",\"name\":\"Résidence\"}]" : "{}")
                    .getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(code, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        planning.start();
        r.add("spring.cloud.discovery.client.simple.instances.planning[0].uri",
                () -> "http://127.0.0.1:" + planning.getAddress().getPort());
    }

    @AfterAll
    static void stop() { planning.stop(0); }

    @Autowired MockMvc mvc;
    @Autowired BudgetEventListener listener;
    @Autowired BudgetLineRepository lines;
    @Autowired CostEntryRepository costs;
    @MockitoBean RabbitTemplate rabbit;
    @MockitoBean FileStorageService storage;

    BudgetLine lineA;
    BudgetLine lineB;
    CostEntry costA;
    CostEntry costB;

    @BeforeEach
    void rows() {
        lineA = line(A);
        lineB = line(B);
        costA = cost(lineA);
        costB = cost(lineB);
        calls.set(0);
    }

    // la base H2 est partagée avec les autres classes de test : on retire ses propres lignes
    @AfterEach
    void clean() {
        for (UUID site : List.of(A, B)) {
            lines.deleteAll(lines.findByProjectId(site));   // les coûts partent avec (cascade)
        }
    }

    BudgetLine line(UUID projectId) {
        BudgetLine line = new BudgetLine();
        line.setProjectId(projectId);
        line.setCategory(Category.LABOR);
        line.setAmount(new BigDecimal("1000.00"));
        return lines.save(line);
    }

    CostEntry cost(BudgetLine line) {
        CostEntry cost = new CostEntry();
        cost.setSource(CostSource.LABOR);
        cost.setAmount(new BigDecimal("100.00"));
        cost.setOccurredAt(Instant.EPOCH);
        cost.setBudgetLine(line);
        return costs.save(cost);
    }

    static RequestPostProcessor caller(String companyId, String role) {
        return jwt().jwt(j -> j.claim("companyId", companyId).claim("realm_access", Map.of("roles", List.of(role))));
    }

    static RequestPostProcessor manager() { return caller(CA.toString(), "PROJECT_MANAGER"); }

    static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    static String lineBody(UUID projectId) {
        return "{\"projectId\":\"" + projectId + "\",\"category\":\"LABOR\",\"amount\":500.00}";
    }

    String costsOf(BudgetLine line) { return "/budget-lines/" + line.getId() + "/costs"; }

    void count(String path, RequestPostProcessor who, int expected) throws Exception {
        mvc.perform(get(path).with(who)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(expected));
    }

    // Les listes ne gardent que le chantier A, avec un seul appel à planning par requête.
    @Test
    void listsOnlyHisSites() throws Exception {
        mvc.perform(get("/budget-lines").with(manager())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(lineA.getId().toString()));
        assertThat(calls).hasValue(1);
        count("/budget-lines?projectId=" + B, manager(), 0);
        count(costsOf(lineA), manager(), 1);
        count("/projects/" + A + "/costs", manager(), 1);
        count("/projects/" + B + "/costs", manager(), 0);
        mvc.perform(get("/projects/" + A + "/budget").with(manager())).andExpect(status().isOk())
                .andExpect(jsonPath("$.spent").value(100.0));
    }

    // Lire, modifier, supprimer sur le chantier B : 404, et les lignes sont toujours là.
    @Test
    void rowsOfAnotherCompanyAreNotFound() throws Exception {
        Map<String, String> bodies = Map.of("/budget-lines/" + lineB.getId(), lineBody(A),
                costsOf(lineB) + "/" + costB.getId(), COST_BODY);
        for (var row : bodies.entrySet()) {
            mvc.perform(get(row.getKey()).with(manager())).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("ligne de budget introuvable : " + lineB.getId()));
            mvc.perform(json(put(row.getKey()), row.getValue()).with(manager())).andExpect(status().isNotFound());
            mvc.perform(delete(row.getKey()).with(manager())).andExpect(status().isNotFound());
        }
        mvc.perform(get(costsOf(lineB)).with(manager())).andExpect(status().isNotFound());
        mvc.perform(get("/projects/" + B + "/budget").with(manager())).andExpect(status().isNotFound());
        unchanged();
    }

    // Créer sur le chantier B, ou y déplacer une ligne du chantier A : refusé de la même façon.
    @Test
    void writingToAnotherCompanysSiteIsRefused() throws Exception {
        mvc.perform(json(post("/budget-lines"), lineBody(B)).with(manager())).andExpect(status().isNotFound());
        mvc.perform(json(post(costsOf(lineB)), COST_BODY).with(manager())).andExpect(status().isNotFound());
        mvc.perform(json(put("/budget-lines/" + lineA.getId()), lineBody(B)).with(manager())).andExpect(status().isNotFound());
        unchanged();
    }

    // Sur son chantier, tout marche, toujours avec un seul appel par requête.
    @Test
    void hisOwnSiteStillWorks() throws Exception {
        mvc.perform(json(put("/budget-lines/" + lineA.getId()), lineBody(A)).with(manager())).andExpect(status().isOk());
        assertThat(calls).hasValue(1);
        mvc.perform(json(post(costsOf(lineA)), COST_BODY).with(manager())).andExpect(status().isCreated());
        assertThat(calls).hasValue(2);
        mvc.perform(delete(costsOf(lineA) + "/" + costA.getId()).with(manager())).andExpect(status().isNoContent());
        mvc.perform(json(post("/budget-lines"), lineBody(A)).with(manager())).andExpect(status().isCreated());
        mvc.perform(delete("/budget-lines/" + lineA.getId()).with(manager())).andExpect(status().isNoContent());
        assertThat(lines.existsById(lineA.getId())).isFalse();
    }

    @Test
    void aTokenWithoutCompanySeesBothAndAnAdminNothing() throws Exception {
        RequestPostProcessor noCompany = jwt().jwt(j -> j.claim("realm_access", Map.of("roles", List.of("PROJECT_MANAGER"))));
        count("/budget-lines?projectId=" + A, noCompany, 1);
        count("/budget-lines?projectId=" + B, noCompany, 1);
        count("/projects/" + B + "/costs", noCompany, 1);
        mvc.perform(get("/budget-lines/" + lineB.getId()).with(noCompany)).andExpect(status().isOk());
        // refusé par RoleRules, avant ce filtre
        mvc.perform(get("/budget-lines").with(caller(CA.toString(), "ADMIN"))).andExpect(status().isForbidden());
        assertThat(calls).hasValue(0);
    }

    // Planning en panne : 503, jamais toutes les lignes. companyId illisible : aucune ligne.
    @Test
    void planningDownNeverShowsEverything() throws Exception {
        RequestPostProcessor down = caller(DOWN.toString(), "PROJECT_MANAGER");
        mvc.perform(get("/budget-lines").with(down)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("planning indisponible"));
        mvc.perform(get("/budget-lines/" + lineA.getId()).with(down)).andExpect(status().isServiceUnavailable());
        count("/budget-lines", caller("", "PROJECT_MANAGER"), 0);
    }

    // Les factures suivent leur ligne de budget.
    @Test
    void invoicesFollowTheirLine() throws Exception {
        mvc.perform(get("/budget-lines/" + lineB.getId() + "/invoices").with(manager())).andExpect(status().isNotFound());
        mvc.perform(delete("/budget-lines/" + lineB.getId() + "/invoices/a.pdf").with(manager())).andExpect(status().isNotFound());
        verifyNoInteractions(storage);
        mvc.perform(get("/budget-lines/" + lineA.getId() + "/invoices").with(manager())).andExpect(status().isOk());
    }

    // Le listener n'a pas d'appelant : le coût est enregistré, quel que soit le chantier.
    @Test
    void theEventListenerStillRecordsACost() {
        listener.onHoursLogged(new HoursLogged(B, new BigDecimal("8"), new BigDecimal("18.50"), null), UUID.randomUUID().toString());
        assertThat(costs.findByBudgetLineId(lineB.getId())).extracting(CostEntry::getAmount)
                .containsExactlyInAnyOrder(new BigDecimal("100.00"), new BigDecimal("148.00"));
    }

    void unchanged() {
        assertThat(lines.findById(lineA.getId()).orElseThrow().getProjectId()).isEqualTo(A);
        assertThat(lines.findByProjectId(B)).extracting(BudgetLine::getId).containsExactly(lineB.getId());
        assertThat(costs.findByBudgetLineId(lineB.getId())).extracting(CostEntry::getAmount)
                .containsExactly(new BigDecimal("100.00"));
    }

    // Sécurité éteinte, synchro allumée : les deux chantiers sont visibles et planning n'est pas appelé.
    @Nested
    @TestPropertySource(properties = "buildwise.security.enabled=false")
    class SecurityOff {
        @Autowired MockMvc open;

        @Test
        void listsAreUnchanged() throws Exception {
            for (UUID site : List.of(A, B)) {
                open.perform(get("/budget-lines?projectId=" + site)).andExpect(status().isOk())
                        .andExpect(jsonPath("$.length()").value(1));
            }
            open.perform(get("/budget-lines/" + lineB.getId())).andExpect(status().isOk());
            assertThat(calls).hasValue(0);
        }
    }
}
