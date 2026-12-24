package com.dynamika.buildwise.materials;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.materials.enums.OrderStatus;
import com.dynamika.buildwise.materials.model.Material;
import com.dynamika.buildwise.materials.model.MaterialOrder;
import com.dynamika.buildwise.materials.model.ShortageReport;
import com.dynamika.buildwise.materials.model.SiteStock;
import com.dynamika.buildwise.materials.repository.MaterialOrderRepository;
import com.dynamika.buildwise.materials.repository.MaterialRepository;
import com.dynamika.buildwise.materials.repository.ShortageReportRepository;
import com.dynamika.buildwise.materials.repository.SiteStockRepository;
import com.mongodb.client.MongoClient;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.bson.Document;
import org.bson.UuidRepresentation;
import org.bson.codecs.UuidCodec;
import org.bson.types.Decimal128;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.convert.MongoConverter;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

// Tourne sans MongoDB, Redis ni Floci : les repositories sont simulés.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MaterialsApplicationTests {

    @Autowired MockMvc mvc;
    @MockitoBean MaterialRepository materials;
    @MockitoBean SiteStockRepository stocks;
    @MockitoBean ShortageReportRepository shortages;
    @MockitoBean MaterialOrderRepository orders;
    @Autowired MongoClient mongoClient;
    @Autowired PlatformTransactionManager tx;
    @Autowired MongoConverter converter;

    static final UUID M1 = UUID.fromString("b0000000-0000-0000-0000-000000000001");
    static final UUID M2 = UUID.fromString("b0000000-0000-0000-0000-000000000002");
    static final UUID NOTHING = UUID.fromString("b0000000-0000-0000-0000-0000000000ff");
    static final UUID P1 = UUID.fromString("d0000000-0000-0000-0000-000000000001");
    static final UUID S1 = UUID.fromString("f0000000-0000-0000-0000-000000000001");
    static final UUID R1 = UUID.fromString("f1000000-0000-0000-0000-000000000001");
    static final UUID O1 = UUID.fromString("f2000000-0000-0000-0000-000000000001");
    static final Instant REPORTED = Instant.parse("2026-11-01T08:00:00Z");

    static final Material CIMENT = new Material(M1, "Ciment CEM II 42,5", "sac", new BigDecimal("12.90"), "ciment",
            Map.of("poidsSacKg", 50));
    static final SiteStock STOCK = new SiteStock(S1, P1, M1, new BigDecimal("120"), new BigDecimal("20"));
    static final ShortageReport REPORT = new ShortageReport(R1, S1, new BigDecimal("30"), REPORTED);
    static final MaterialOrder ORDER = new MaterialOrder(O1, P1, M1, new BigDecimal("50"), OrderStatus.ORDERED);

    static final String MATERIAL_BODY = """
            {"name":"Ciment CEM II 42,5","unit":"sac","unitPrice":12.90,"category":"ciment","specs":{"poidsSacKg":50}}""";
    static final String STOCK_BODY = "{\"projectId\":\"" + P1 + "\",\"quantity\":120,\"threshold\":20}";
    static final String ORDER_BODY = "{\"projectId\":\"" + P1 + "\",\"materialId\":\"" + M1 + "\",\"quantity\":50}";

    static String shortage(UUID siteStockId) {
        return "{\"siteStockId\":\"" + siteStockId + "\",\"missingQty\":30}";
    }

    @Test
    void servesOpenApi() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/materials/{id}']").exists())
                .andExpect(jsonPath("$.paths['/materials/{materialId}/site-stocks']").exists())
                .andExpect(jsonPath("$.paths['/materials/{materialId}/site-stocks/{id}']").exists())
                .andExpect(jsonPath("$.paths['/projects/{projectId}/material-stock']").exists())
                .andExpect(jsonPath("$.paths['/material-shortages/{id}']").exists())
                .andExpect(jsonPath("$.paths['/material-orders/{id}']").exists())
                .andExpect(jsonPath("$.paths['/material-orders/{orderId}/delivery-notes']").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void materialCrud() throws Exception {
        when(materials.save(any())).then(returnsFirstArg());
        when(materials.findById(M1)).thenReturn(Optional.of(CIMENT));
        when(materials.findAll()).thenReturn(List.of(CIMENT));

        mvc.perform(get("/materials")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(M1.toString()))
                .andExpect(jsonPath("$[0].specs.poidsSacKg").value(50));
        mvc.perform(get("/materials/" + M1)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unitPrice").value(12.90));
        mvc.perform(get("/materials/" + NOTHING)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("matériau introuvable : " + NOTHING));

        // création : le service génère l'UUID
        mvc.perform(post("/materials").contentType(MediaType.APPLICATION_JSON).content(MATERIAL_BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNotEmpty());
        mvc.perform(put("/materials/" + M1).contentType(MediaType.APPLICATION_JSON).content(MATERIAL_BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(M1.toString()));
        mvc.perform(put("/materials/" + NOTHING).contentType(MediaType.APPLICATION_JSON).content(MATERIAL_BODY))
                .andExpect(status().isNotFound());
        mvc.perform(post("/materials").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"unit\":\"sac\",\"unitPrice\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.unitPrice").exists())
                .andExpect(jsonPath("$.errors.category").exists());

        mvc.perform(delete("/materials/" + M1)).andExpect(status().isNoContent());
        mvc.perform(delete("/materials/" + NOTHING)).andExpect(status().isNotFound());
        // une commande sur le matériau suffit à bloquer la suppression, une ligne de stock aussi
        when(orders.existsByMaterialId(M1)).thenReturn(true);
        mvc.perform(delete("/materials/" + M1)).andExpect(status().isConflict());
        when(orders.existsByMaterialId(M1)).thenReturn(false);
        when(stocks.existsByMaterialId(M1)).thenReturn(true);
        mvc.perform(delete("/materials/" + M1)).andExpect(status().isConflict());
    }

    // SiteStock * -- 1 Material : le matériau du chemin doit exister, un seul stock par (chantier, matériau).
    @Test
    void siteStockUnderAnExistingMaterial() throws Exception {
        when(stocks.save(any())).then(returnsFirstArg());
        when(materials.existsById(M1)).thenReturn(true);
        when(materials.existsById(M2)).thenReturn(true);
        when(stocks.findById(S1)).thenReturn(Optional.of(STOCK));
        when(stocks.findByMaterialId(M1)).thenReturn(List.of(STOCK));
        when(stocks.findByProjectId(P1)).thenReturn(List.of(STOCK));

        String base = "/materials/" + M1 + "/site-stocks";
        mvc.perform(post(base).contentType(MediaType.APPLICATION_JSON).content(STOCK_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.materialId").value(M1.toString()))
                .andExpect(jsonPath("$.projectId").value(P1.toString()));
        mvc.perform(post("/materials/" + NOTHING + "/site-stocks").contentType(MediaType.APPLICATION_JSON)
                        .content(STOCK_BODY))
                .andExpect(status().isNotFound());
        mvc.perform(post(base).contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.projectId").exists())
                .andExpect(jsonPath("$.errors.quantity").exists())
                .andExpect(jsonPath("$.errors.threshold").exists());

        mvc.perform(get(base)).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(S1.toString()));
        mvc.perform(get(base + "/" + S1)).andExpect(status().isOk());
        // la ligne existe, mais pas sous ce matériau
        mvc.perform(get("/materials/" + M2 + "/site-stocks/" + S1)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("stock de chantier introuvable : " + S1));
        mvc.perform(get("/projects/" + P1 + "/material-stock")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].materialId").value(M1.toString()));

        // le couple (P1, M1) a déjà sa ligne : 409 à la création, mais la ligne elle-même peut être modifiée
        when(stocks.findByProjectIdAndMaterialId(P1, M1)).thenReturn(Optional.of(STOCK));
        mvc.perform(post(base).contentType(MediaType.APPLICATION_JSON).content(STOCK_BODY))
                .andExpect(status().isConflict());
        mvc.perform(put(base + "/" + S1).contentType(MediaType.APPLICATION_JSON).content(STOCK_BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(S1.toString()));

        mvc.perform(delete(base + "/" + S1)).andExpect(status().isNoContent());
        when(shortages.existsBySiteStockId(S1)).thenReturn(true);
        mvc.perform(delete(base + "/" + S1)).andExpect(status().isConflict());
    }

    // ShortageReport * -- 1 SiteStock : la ligne de stock doit exister ; reportedAt est fixé à la création.
    @Test
    void shortageNeedsAnExistingSiteStock() throws Exception {
        when(shortages.save(any())).then(returnsFirstArg());
        when(stocks.existsById(S1)).thenReturn(true);
        when(shortages.findById(R1)).thenReturn(Optional.of(REPORT));
        when(shortages.findBySiteStockId(S1)).thenReturn(List.of(REPORT));

        mvc.perform(post("/material-shortages").contentType(MediaType.APPLICATION_JSON).content(shortage(S1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.siteStockId").value(S1.toString()))
                .andExpect(jsonPath("$.reportedAt").isNotEmpty());
        mvc.perform(post("/material-shortages").contentType(MediaType.APPLICATION_JSON).content(shortage(NOTHING)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("stock de chantier introuvable : " + NOTHING));
        mvc.perform(post("/material-shortages").contentType(MediaType.APPLICATION_JSON).content("{\"missingQty\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.siteStockId").exists())
                .andExpect(jsonPath("$.errors.missingQty").exists());

        mvc.perform(put("/material-shortages/" + R1).contentType(MediaType.APPLICATION_JSON).content(shortage(S1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reportedAt").value(REPORTED.toString()));
        mvc.perform(get("/material-shortages").param("siteStockId", S1.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(R1.toString()));
        mvc.perform(get("/material-shortages/" + NOTHING)).andExpect(status().isNotFound());
        mvc.perform(delete("/material-shortages/" + R1)).andExpect(status().isNoContent());
    }

    // Material 1 -- * MaterialOrder : le matériau doit exister ; une commande commence à ORDERED.
    @Test
    void orderNeedsAnExistingMaterial() throws Exception {
        when(orders.save(any())).then(returnsFirstArg());
        when(materials.existsById(M1)).thenReturn(true);
        when(orders.findById(O1)).thenReturn(Optional.of(ORDER));
        when(orders.findByProjectId(P1)).thenReturn(List.of(ORDER));

        mvc.perform(post("/material-orders").contentType(MediaType.APPLICATION_JSON).content(ORDER_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.status").value("ORDERED"));
        mvc.perform(post("/material-orders").contentType(MediaType.APPLICATION_JSON)
                        .content(ORDER_BODY.replace(M1.toString(), NOTHING.toString())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("matériau introuvable : " + NOTHING));

        String withStatus = ORDER_BODY.replace("}", ",\"status\":\"CANCELLED\"}");
        mvc.perform(put("/material-orders/" + O1).contentType(MediaType.APPLICATION_JSON).content(withStatus))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        // le PUT exige le statut ; un statut hors de l'enum est refusé
        mvc.perform(put("/material-orders/" + O1).contentType(MediaType.APPLICATION_JSON).content(ORDER_BODY))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.status").exists());
        mvc.perform(put("/material-orders/" + O1).contentType(MediaType.APPLICATION_JSON)
                        .content(withStatus.replace("CANCELLED", "LOST")))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/material-orders/" + NOTHING).contentType(MediaType.APPLICATION_JSON).content(withStatus))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("commande introuvable : " + NOTHING));

        mvc.perform(get("/material-orders").param("projectId", P1.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(O1.toString()));
        mvc.perform(delete("/material-orders/" + O1)).andExpect(status().isNoContent());
        mvc.perform(delete("/material-orders/" + NOTHING)).andExpect(status().isNotFound());
    }

    // UUID en binaire standard, BigDecimal en Decimal128, transactions MongoDB : les trois réglages du service.
    @Test
    void mongoSettings() {
        UuidCodec uuidCodec = (UuidCodec) mongoClient.getDatabase("materials_db").getCodecRegistry().get(UUID.class);
        assertThat(uuidCodec.getUuidRepresentation()).isEqualTo(UuidRepresentation.STANDARD);
        assertThat(tx).isInstanceOf(MongoTransactionManager.class);
        Document doc = new Document();
        converter.write(CIMENT, doc);
        assertThat(doc.get("_id")).isEqualTo(M1);
        assertThat(doc.get("unitPrice")).isInstanceOf(Decimal128.class);
    }
}
