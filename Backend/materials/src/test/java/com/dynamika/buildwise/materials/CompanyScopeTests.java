package com.dynamika.buildwise.materials;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.materials.enums.OrderStatus;
import com.dynamika.buildwise.materials.files.FileStorageService;
import com.dynamika.buildwise.materials.model.Material;
import com.dynamika.buildwise.materials.model.MaterialOrder;
import com.dynamika.buildwise.materials.model.ShortageReport;
import com.dynamika.buildwise.materials.model.SiteStock;
import com.dynamika.buildwise.materials.repository.MaterialOrderRepository;
import com.dynamika.buildwise.materials.repository.MaterialRepository;
import com.dynamika.buildwise.materials.repository.ShortageReportRepository;
import com.dynamika.buildwise.materials.repository.SiteStockRepository;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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

// Le filtre par entreprise (CompanyScope et ses décorateurs) contre un faux planning, et le stock à la livraison.
// Chantier A : entreprise CA. Chantier B : une autre entreprise. Repositories simulés : pas de MongoDB.
@SpringBootTest(properties = {"buildwise.security.enabled=true", "buildwise.sync.enabled=true",
        "resilience4j.circuitbreaker.configs.default.minimum-number-of-calls=100"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CompanyScopeTests {

    static final UUID CA = UUID.fromString("c0000000-0000-0000-0000-00000000000a");
    static final UUID DOWN = UUID.fromString("c0000000-0000-0000-0000-000000000500");
    static final UUID A = UUID.fromString("d0000000-0000-0000-0000-00000000000a");
    static final UUID B = UUID.fromString("d0000000-0000-0000-0000-00000000000b");
    static final UUID M1 = UUID.fromString("b0000000-0000-0000-0000-000000000001");
    static final SiteStock STOCK_A = new SiteStock(UUID.randomUUID(), A, M1, new BigDecimal("120"), new BigDecimal("20"));
    static final SiteStock STOCK_B = new SiteStock(UUID.randomUUID(), B, M1, new BigDecimal("80"), new BigDecimal("20"));
    static final MaterialOrder ORDER_A = new MaterialOrder(UUID.randomUUID(), A, M1, new BigDecimal("50"), OrderStatus.ORDERED);
    static final MaterialOrder ORDER_B = new MaterialOrder(UUID.randomUUID(), B, M1, new BigDecimal("50"), OrderStatus.ORDERED);
    static final ShortageReport REPORT_A = new ShortageReport(UUID.randomUUID(), STOCK_A.id(), BigDecimal.TEN, Instant.EPOCH);
    static final ShortageReport REPORT_B = new ShortageReport(UUID.randomUUID(), STOCK_B.id(), BigDecimal.TEN, Instant.EPOCH);
    static final RequestPostProcessor NO_COMPANY =
            jwt().jwt(j -> j.claim("realm_access", Map.of("roles", List.of("PROJECT_MANAGER"))));
    static final String STOCKS = "/materials/" + M1 + "/site-stocks";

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
    @MockitoBean MaterialRepository materials;
    @MockitoBean SiteStockRepository stocks;
    @MockitoBean ShortageReportRepository shortages;
    @MockitoBean MaterialOrderRepository orders;
    @MockitoBean FileStorageService storage;

    @BeforeEach
    void rows() {
        calls.set(0);
        when(materials.existsById(M1)).thenReturn(true);
        when(materials.findById(M1)).thenReturn(Optional.of(
                new Material(M1, "Ciment", "sac", new BigDecimal("12.90"), "ciment", Map.of())));
        when(orders.save(any())).then(returnsFirstArg());
        when(stocks.save(any())).then(returnsFirstArg());
        when(shortages.save(any())).then(returnsFirstArg());
        when(orders.findAll()).thenReturn(List.of(ORDER_A, ORDER_B));
        when(orders.findByProjectId(B)).thenReturn(List.of(ORDER_B));
        when(stocks.findByMaterialId(M1)).thenReturn(List.of(STOCK_A, STOCK_B));
        when(stocks.findByProjectId(A)).thenReturn(List.of(STOCK_A));
        when(stocks.findByProjectId(B)).thenReturn(List.of(STOCK_B));
        when(shortages.findAll()).thenReturn(List.of(REPORT_A, REPORT_B));
        for (MaterialOrder o : List.of(ORDER_A, ORDER_B)) {
            when(orders.findById(o.id())).thenReturn(Optional.of(o));
        }
        for (SiteStock s : List.of(STOCK_A, STOCK_B)) {
            when(stocks.findById(s.id())).thenReturn(Optional.of(s));
            when(stocks.existsById(s.id())).thenReturn(true);
        }
        for (ShortageReport s : List.of(REPORT_A, REPORT_B)) {
            when(shortages.findById(s.id())).thenReturn(Optional.of(s));
        }
        when(stocks.findAllById(any())).then(call -> {
            List<SiteStock> found = new ArrayList<>();
            for (UUID id : call.<Iterable<UUID>>getArgument(0)) {
                stocks.findById(id).ifPresent(found::add);
            }
            return found;
        });
    }

    static RequestPostProcessor caller(String companyId, String role) {
        return jwt().jwt(j -> j.claim("companyId", companyId).claim("realm_access", Map.of("roles", List.of(role))));
    }

    static RequestPostProcessor manager() { return caller(CA.toString(), "PROJECT_MANAGER"); }

    // Qui a le droit d'écrire (RoleRules) : le chef de chantier les pénuries, le responsable achats tout le reste.
    static RequestPostProcessor writer(String path) {
        return caller(CA.toString(), path.startsWith("/material-shortages") ? "SITE_MANAGER" : "PURCHASING_MANAGER");
    }

    static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    static String orderBody(UUID projectId, String status) {
        return "{\"projectId\":\"" + projectId + "\",\"materialId\":\"" + M1 + "\",\"quantity\":50,\"status\":\"" + status + "\"}";
    }

    static String stockBody(UUID projectId) {
        return "{\"projectId\":\"" + projectId + "\",\"quantity\":10,\"threshold\":5}";
    }

    static String shortageBody(SiteStock stock) {
        return "{\"siteStockId\":\"" + stock.id() + "\",\"missingQty\":30}";
    }

    void count(String path, RequestPostProcessor who, int expected) throws Exception {
        mvc.perform(get(path).with(who)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(expected));
    }

    // Chaque liste ne garde que le chantier A, avec un seul appel à planning par requête.
    @Test
    void listsOnlyHisSites() throws Exception {
        mvc.perform(get("/material-orders").with(manager())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].projectId").value(A.toString()));
        assertThat(calls).hasValue(1);
        mvc.perform(get(STOCKS).with(manager())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].projectId").value(A.toString()));
        assertThat(calls).hasValue(2);
        mvc.perform(get("/material-shortages").with(manager())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(REPORT_A.id().toString()));
        assertThat(calls).hasValue(3);
        count("/projects/" + A + "/material-stock", manager(), 1);
        count("/projects/" + B + "/material-stock", manager(), 0);
        count("/material-orders?projectId=" + B, manager(), 0);
    }

    // Lire, modifier, supprimer une ligne du chantier B : 404, et rien n'est écrit.
    @Test
    void rowsOfAnotherCompanyAreNotFound() throws Exception {
        Map<String, String> bodies = Map.of(
                "/material-orders/" + ORDER_B.id(), orderBody(A, "ORDERED"),
                STOCKS + "/" + STOCK_B.id(), stockBody(A),
                "/material-shortages/" + REPORT_B.id(), shortageBody(STOCK_A));
        for (var row : bodies.entrySet()) {
            mvc.perform(get(row.getKey()).with(manager())).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").isNotEmpty());
            mvc.perform(json(put(row.getKey()), row.getValue()).with(writer(row.getKey()))).andExpect(status().isNotFound());
            mvc.perform(delete(row.getKey()).with(writer(row.getKey()))).andExpect(status().isNotFound());
        }
        nothingWritten();
    }

    // Créer sur le chantier B, ou y déplacer une ligne du chantier A : refusé de la même façon.
    @Test
    void writingToAnotherCompanysSiteIsRefused() throws Exception {
        mvc.perform(json(post("/material-orders"), orderBody(B, "ORDERED")).with(writer("/material-orders"))).andExpect(status().isNotFound());
        mvc.perform(json(post(STOCKS), stockBody(B)).with(writer(STOCKS))).andExpect(status().isNotFound());
        mvc.perform(json(post("/material-shortages"), shortageBody(STOCK_B)).with(writer("/material-shortages"))).andExpect(status().isNotFound());
        mvc.perform(json(put("/material-orders/" + ORDER_A.id()), orderBody(B, "DELIVERED")).with(writer("/material-orders")))
                .andExpect(status().isNotFound());
        mvc.perform(json(put(STOCKS + "/" + STOCK_A.id()), stockBody(B)).with(writer(STOCKS))).andExpect(status().isNotFound());
        mvc.perform(json(put("/material-shortages/" + REPORT_A.id()), shortageBody(STOCK_B)).with(writer("/material-shortages")))
                .andExpect(status().isNotFound());
        nothingWritten();
    }

    // Sur son chantier, tout marche, toujours avec un seul appel par requête.
    @Test
    void hisOwnSiteStillWorks() throws Exception {
        mvc.perform(json(post("/material-orders"), orderBody(A, "ORDERED")).with(writer("/material-orders"))).andExpect(status().isCreated());
        assertThat(calls).hasValue(1);
        mvc.perform(json(put("/material-orders/" + ORDER_A.id()), orderBody(A, "CANCELLED")).with(writer("/material-orders")))
                .andExpect(status().isOk());
        assertThat(calls).hasValue(2);
        mvc.perform(json(post("/material-shortages"), shortageBody(STOCK_A)).with(writer("/material-shortages"))).andExpect(status().isCreated());
        mvc.perform(delete("/material-orders/" + ORDER_A.id()).with(writer("/material-orders"))).andExpect(status().isNoContent());
    }

    @Test
    void aTokenWithoutCompanySeesBothAndAnAdminNothing() throws Exception {
        count("/material-orders", NO_COMPANY, 2);
        count(STOCKS, NO_COMPANY, 2);
        count("/material-shortages", NO_COMPANY, 2);
        mvc.perform(get("/material-orders/" + ORDER_B.id()).with(NO_COMPANY)).andExpect(status().isOk());
        // refusé par RoleRules, avant ce filtre
        mvc.perform(get("/material-orders").with(caller(CA.toString(), "ADMIN"))).andExpect(status().isForbidden());
        assertThat(calls).hasValue(0);
    }

    // Planning en panne : 503, jamais toutes les lignes. companyId illisible : aucune ligne.
    @Test
    void planningDownNeverShowsEverything() throws Exception {
        RequestPostProcessor down = caller(DOWN.toString(), "PROJECT_MANAGER");
        mvc.perform(get("/material-orders").with(down)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("planning indisponible"));
        mvc.perform(get("/material-orders/" + ORDER_A.id()).with(down)).andExpect(status().isServiceUnavailable());
        count("/material-orders", caller("", "PROJECT_MANAGER"), 0);
    }

    // Les bons de livraison suivent leur commande.
    @Test
    void deliveryNotesFollowTheirOrder() throws Exception {
        String notes = "/material-orders/%s/delivery-notes";
        mvc.perform(get(notes.formatted(ORDER_B.id())).with(manager())).andExpect(status().isNotFound());
        mvc.perform(get(notes.formatted(ORDER_B.id()) + "/a.pdf/url").with(manager())).andExpect(status().isNotFound());
        mvc.perform(delete(notes.formatted(ORDER_B.id()) + "/a.pdf").with(writer("/material-orders"))).andExpect(status().isNotFound());
        mvc.perform(get(notes.formatted("pas-un-uuid")).with(manager())).andExpect(status().isNotFound());
        verifyNoInteractions(storage);
        mvc.perform(get(notes.formatted(ORDER_A.id())).with(manager())).andExpect(status().isOk());
        mvc.perform(get(notes.formatted("pas-un-uuid")).with(NO_COMPANY)).andExpect(status().isOk());   // non limité : comme avant
    }

    // Livrer 50 sacs : 120 + 50 une seule fois, seuil inchangé ; la commande déjà livrée n'ajoute rien.
    @Test
    void deliveryIncreasesTheStockOnce() throws Exception {
        when(stocks.findByProjectIdAndMaterialId(A, M1)).thenReturn(Optional.of(STOCK_A));
        deliverTwice();
        assertThat(savedStock()).isEqualTo(
                new SiteStock(STOCK_A.id(), A, M1, new BigDecimal("170"), new BigDecimal("20")));
    }

    @Test
    void deliveryCreatesTheMissingStockLine() throws Exception {
        deliverTwice();
        SiteStock created = savedStock();
        assertThat(created.id()).isNotNull();
        assertThat(created).isEqualTo(new SiteStock(created.id(), A, M1, new BigDecimal("50"), BigDecimal.ZERO));
    }

    void deliverTwice() throws Exception {
        for (OrderStatus before : List.of(OrderStatus.ORDERED, OrderStatus.DELIVERED)) {
            when(orders.findById(ORDER_A.id())).thenReturn(Optional.of(
                    new MaterialOrder(ORDER_A.id(), A, M1, new BigDecimal("50"), before)));
            mvc.perform(json(put("/material-orders/" + ORDER_A.id()), orderBody(A, "DELIVERED")).with(writer("/material-orders")))
                    .andExpect(status().isOk());
        }
    }

    SiteStock savedStock() {
        ArgumentCaptor<SiteStock> saved = ArgumentCaptor.forClass(SiteStock.class);
        verify(stocks, times(1)).save(saved.capture());
        return saved.getValue();
    }

    void nothingWritten() {
        verify(orders, never()).save(any());
        verify(orders, never()).deleteById(any());
        verify(stocks, never()).save(any());
        verify(stocks, never()).deleteById(any());
        verify(shortages, never()).save(any());
        verify(shortages, never()).deleteById(any());
    }

    // Sécurité éteinte, synchro allumée : les listes sont entières et planning n'est pas appelé.
    @Nested
    @TestPropertySource(properties = "buildwise.security.enabled=false")
    class SecurityOff {
        @Autowired MockMvc open;
        @Autowired MaterialOrderRepository openOrders;

        @Test
        void listsAreUnchanged() throws Exception {
            when(openOrders.findAll()).thenReturn(List.of(ORDER_A, ORDER_B));
            open.perform(get("/material-orders")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
            assertThat(calls).hasValue(0);
        }
    }
}
