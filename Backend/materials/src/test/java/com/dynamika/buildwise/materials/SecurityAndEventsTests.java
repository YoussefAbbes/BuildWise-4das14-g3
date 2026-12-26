package com.dynamika.buildwise.materials;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.materials.enums.OrderStatus;
import com.dynamika.buildwise.materials.events.MaterialDelivered;
import com.dynamika.buildwise.materials.events.MaterialShortage;
import com.dynamika.buildwise.materials.events.MaterialUpserted;
import com.dynamika.buildwise.materials.model.Material;
import com.dynamika.buildwise.materials.model.MaterialOrder;
import com.dynamika.buildwise.materials.model.SiteStock;
import com.dynamika.buildwise.materials.repository.MaterialOrderRepository;
import com.dynamika.buildwise.materials.repository.MaterialRepository;
import com.dynamika.buildwise.materials.repository.ShortageReportRepository;
import com.dynamika.buildwise.materials.repository.SiteStockRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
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

// Les deux interrupteurs allumés (MaterialsApplicationTests couvre le cas par défaut : éteints).
// RabbitTemplate et repositories simulés : ni RabbitMQ, ni MongoDB, ni Keycloak nécessaires.
@SpringBootTest(properties = {"buildwise.security.enabled=true", "buildwise.events.enabled=true"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAndEventsTests {

    static final UUID M1 = UUID.fromString("b0000000-0000-0000-0000-000000000001");
    static final UUID P1 = UUID.fromString("d0000000-0000-0000-0000-000000000001");
    static final UUID S1 = UUID.fromString("f0000000-0000-0000-0000-000000000001");
    static final UUID O1 = UUID.fromString("f2000000-0000-0000-0000-000000000001");
    static final Material CIMENT = new Material(M1, "Ciment CEM II 42,5", "sac", new BigDecimal("12.90"), "ciment",
            Map.of());
    static final SiteStock STOCK = new SiteStock(S1, P1, M1, new BigDecimal("120"), new BigDecimal("20"));
    static final String MATERIAL_BODY = """
            {"name":"Ciment CEM II 42,5","unit":"sac","unitPrice":12.90,"category":"ciment"}""";

    @Autowired MockMvc mvc;
    @MockitoBean RabbitTemplate rabbit;
    @MockitoBean MaterialRepository materials;
    @MockitoBean SiteStockRepository stocks;
    @MockitoBean ShortageReportRepository shortages;
    @MockitoBean MaterialOrderRepository orders;

    static RequestPostProcessor as(String role) {
        return jwt().jwt(j -> j.claim("realm_access", Map.of("roles", List.of(role))));
    }

    static String order(OrderStatus status) {
        return "{\"projectId\":\"" + P1 + "\",\"materialId\":\"" + M1 + "\",\"quantity\":50,\"status\":\"" + status + "\"}";
    }

    Object sent(String routingKey) {
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(rabbit).convertAndSend(eq("buildwise.events"), eq(routingKey), event.capture(),
                any(MessagePostProcessor.class));
        return event.getValue();
    }

    @Test
    void withoutATokenOnlyActuatorAndSwaggerAnswer() throws Exception {
        mvc.perform(get("/materials")).andExpect(status().isUnauthorized());
        mvc.perform(get("/materials").header("Authorization", "Bearer pas-un-jeton")).andExpect(status().isUnauthorized());
        mvc.perform(get("/materials").with(as("PURCHASING_MANAGER"))).andExpect(status().isOk());
        // /actuator/info et non /health : la santé interroge MongoDB, absent pendant les tests
        mvc.perform(get("/actuator/info")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearer.scheme").value("bearer"));
    }

    @Test
    void materialCreatedAnnouncesMaterialUpserted() throws Exception {
        when(materials.save(any())).then(returnsFirstArg());
        mvc.perform(post("/materials").with(as("PURCHASING_MANAGER")).contentType(MediaType.APPLICATION_JSON).content(MATERIAL_BODY))
                .andExpect(status().isCreated());
        MaterialUpserted event = (MaterialUpserted) sent("material.upserted");
        assertThat(event.materialId()).isNotNull();
        assertThat(event.name()).isEqualTo("Ciment CEM II 42,5");
    }

    // Le chantier et le matériau viennent de la ligne de stock signalée.
    @Test
    void shortageAnnouncesMaterialShortage() throws Exception {
        when(shortages.save(any())).then(returnsFirstArg());
        when(stocks.existsById(S1)).thenReturn(true);
        when(stocks.findById(S1)).thenReturn(Optional.of(STOCK));
        when(materials.findById(M1)).thenReturn(Optional.of(CIMENT));
        mvc.perform(post("/material-shortages").with(as("SITE_MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"siteStockId\":\"" + S1 + "\",\"missingQty\":30}"))
                .andExpect(status().isCreated());
        assertThat(sent("material.shortage")).isEqualTo(new MaterialShortage(P1, M1, CIMENT.name(), CIMENT.unit(), new BigDecimal("30")));
    }

    // ORDERED -> DELIVERED : un seul événement, coût = 50 × 12,90. Une commande déjà livrée ne repart pas.
    @Test
    void deliveryAnnouncesMaterialDeliveredOnce() throws Exception {
        when(orders.save(any())).then(returnsFirstArg());
        when(materials.existsById(M1)).thenReturn(true);
        when(materials.findById(M1)).thenReturn(Optional.of(CIMENT));
        when(orders.findById(O1)).thenReturn(
                Optional.of(new MaterialOrder(O1, P1, M1, new BigDecimal("50"), OrderStatus.ORDERED)),
                Optional.of(new MaterialOrder(O1, P1, M1, new BigDecimal("50"), OrderStatus.DELIVERED)));

        mvc.perform(put("/material-orders/" + O1).with(as("PURCHASING_MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content(order(OrderStatus.DELIVERED)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DELIVERED"));
        MaterialDelivered event = (MaterialDelivered) sent("material.delivered");
        assertThat(event.projectId()).isEqualTo(P1);
        assertThat(event.materialId()).isEqualTo(M1);
        assertThat(event.quantity()).isEqualByComparingTo("50");
        assertThat(event.cost()).isEqualByComparingTo("645.00");

        mvc.perform(put("/material-orders/" + O1).with(as("PURCHASING_MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content(order(OrderStatus.DELIVERED)))
                .andExpect(status().isOk());
        verify(rabbit).convertAndSend(eq("buildwise.events"), eq("material.delivered"), any(Object.class),
                any(MessagePostProcessor.class));   // toujours un seul
    }

    // Repasser à ORDERED puis à DELIVERED compterait deux fois le stock et le coût ; une autre quantité les rendrait faux.
    @Test
    void aDeliveredOrderNoLongerChanges() throws Exception {
        when(materials.existsById(M1)).thenReturn(true);
        when(orders.findById(O1)).thenReturn(
                Optional.of(new MaterialOrder(O1, P1, M1, new BigDecimal("50"), OrderStatus.DELIVERED)));
        mvc.perform(put("/material-orders/" + O1).with(as("PURCHASING_MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content(order(OrderStatus.ORDERED)))
                .andExpect(status().isConflict());
        mvc.perform(put("/material-orders/" + O1).with(as("PURCHASING_MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content(order(OrderStatus.DELIVERED).replace("50", "60")))
                .andExpect(status().isConflict());
        verify(orders, never()).save(any());
    }

    @Test
    void cancellingAnOrderAnnouncesNothing() throws Exception {
        when(orders.save(any())).then(returnsFirstArg());
        when(materials.existsById(M1)).thenReturn(true);
        when(orders.findById(O1)).thenReturn(
                Optional.of(new MaterialOrder(O1, P1, M1, new BigDecimal("50"), OrderStatus.ORDERED)));
        mvc.perform(put("/material-orders/" + O1).with(as("PURCHASING_MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content(order(OrderStatus.CANCELLED)))
                .andExpect(status().isOk());
        verify(rabbit, never()).convertAndSend(anyString(), anyString(), any(Object.class), any(MessagePostProcessor.class));
    }

    // RabbitMQ éteint : le matériau est quand même enregistré, l'événement est seulement perdu.
    @Test
    void aBrokerFailureDoesNotFailTheRequest() throws Exception {
        when(materials.save(any())).then(returnsFirstArg());
        when(materials.findAll()).thenReturn(List.of(CIMENT));
        doThrow(new AmqpConnectException(new java.net.ConnectException("Connection refused")))
                .when(rabbit).convertAndSend(any(String.class), any(String.class), any(Object.class),
                        any(MessagePostProcessor.class));
        mvc.perform(post("/materials").with(as("PURCHASING_MANAGER")).contentType(MediaType.APPLICATION_JSON).content(MATERIAL_BODY))
                .andExpect(status().isCreated());
        verify(materials).save(any());
    }
}
