package com.dynamika.buildwise.budget;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.budget.enums.Category;
import com.dynamika.buildwise.budget.enums.CostSource;
import com.dynamika.buildwise.budget.events.BudgetEventListener;
import com.dynamika.buildwise.budget.events.BudgetOverrunRisk;
import com.dynamika.buildwise.budget.events.HoursLogged;
import com.dynamika.buildwise.budget.events.MaterialDelivered;
import com.dynamika.buildwise.budget.model.BudgetLine;
import com.dynamika.buildwise.budget.model.CostEntry;
import com.dynamika.buildwise.budget.repository.BudgetLineRepository;
import com.dynamika.buildwise.budget.repository.CostEntryRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// Les deux interrupteurs allumés (BudgetApplicationTests couvre le cas par défaut : éteints).
// auto-startup=false : les listeners existent mais n'ouvrent aucune connexion ; RabbitTemplate simulé.
// Base H2 réelle ; chaque test a son propre chantier.
@SpringBootTest(properties = {"buildwise.security.enabled=true", "buildwise.events.enabled=true",
        "spring.rabbitmq.listener.simple.auto-startup=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAndEventsTests {

    @Autowired MockMvc mvc;
    @Autowired BudgetEventListener listener;
    @Autowired BudgetLineRepository lines;
    @Autowired CostEntryRepository costs;
    @Autowired MessageConverter converter;
    @MockitoBean RabbitTemplate rabbit;

    @BeforeEach
    void reset() { clearInvocations(rabbit); }

    BudgetLine line(UUID projectId, Category category, String amount) {
        BudgetLine line = new BudgetLine();
        line.setProjectId(projectId);
        line.setCategory(category);
        line.setAmount(new BigDecimal(amount));
        return lines.save(line);
    }

    static String id() { return UUID.randomUUID().toString(); }

    void noEventSent() {
        verify(rabbit, never()).convertAndSend(anyString(), anyString(), any(Object.class), any(MessagePostProcessor.class));
    }

    @Test
    void withoutATokenOnlyActuatorAndSwaggerAnswer() throws Exception {
        mvc.perform(get("/budget-lines")).andExpect(status().isUnauthorized());
        mvc.perform(get("/budget-lines").header("Authorization", "Bearer pas-un-jeton")).andExpect(status().isUnauthorized());
        mvc.perform(get("/budget-lines").with(jwt().jwt(j -> j.claim("realm_access", Map.of("roles", List.of("PROJECT_MANAGER")))))).andExpect(status().isOk());
        mvc.perform(get("/actuator/info")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearer.scheme").value("bearer"));
    }

    // 8 h × 18,50 = 148,00 sur la ligne LABOR ; le même message reçu deux fois ne compte qu'une fois.
    @Test
    void hoursLoggedBecomesOneLabourCost() {
        UUID project = UUID.fromString("e1000000-0000-0000-0000-000000000001");
        BudgetLine labour = line(project, Category.LABOR, "10000.00");
        String messageId = id();

        listener.onHoursLogged(new HoursLogged(project, new BigDecimal("8"), new BigDecimal("18.50"), null), messageId);
        listener.onHoursLogged(new HoursLogged(project, new BigDecimal("8"), new BigDecimal("18.50"), null), messageId);

        List<CostEntry> found = costs.findByBudgetLineId(labour.getId());
        assertThat(found).hasSize(1);
        assertThat(found.get(0).getSource()).isEqualTo(CostSource.LABOR);
        assertThat(found.get(0).getAmount()).isEqualByComparingTo("148.00");
        assertThat(found.get(0).getEventId()).isEqualTo(UUID.fromString(messageId));
        // annoncé une seule fois à search ; 148 < 10 000 : pas de risque
        verify(rabbit).convertAndSend(anyString(), eq("budget.cost-upserted"), any(Object.class), any(MessagePostProcessor.class));
        verify(rabbit, never()).convertAndSend(anyString(), eq("budget.overrun-risk"), any(Object.class), any(MessagePostProcessor.class));
    }

    @Test
    void materialDeliveredBecomesOneMaterialCost() {
        UUID project = UUID.fromString("e1000000-0000-0000-0000-000000000002");
        line(project, Category.LABOR, "10000.00");
        BudgetLine materials = line(project, Category.MATERIALS, "10000.00");

        listener.onMaterialDelivered(new MaterialDelivered(project, new BigDecimal("645.00")), id());

        List<CostEntry> found = costs.findByBudgetLineId(materials.getId());
        assertThat(found).hasSize(1);
        assertThat(found.get(0).getSource()).isEqualTo(CostSource.MATERIAL);
        assertThat(found.get(0).getAmount()).isEqualByComparingTo("645.00");
    }

    // Sans chantier ou sans id de message : rien n'est écrit.
    @Test
    void incompleteEventsAreIgnored() {
        UUID project = UUID.fromString("e1000000-0000-0000-0000-000000000003");
        BudgetLine labour = line(project, Category.LABOR, "100.00");
        listener.onHoursLogged(new HoursLogged(null, new BigDecimal("8"), new BigDecimal("18.50"), null), id());
        listener.onHoursLogged(new HoursLogged(project, new BigDecimal("8"), new BigDecimal("18.50"), null), null);
        listener.onHoursLogged(new HoursLogged(project, new BigDecimal("8"), new BigDecimal("18.50"), null), "pas-un-uuid");
        assertThat(costs.findByBudgetLineProjectId(project)).isEmpty();
        assertThat(costs.findByBudgetLineId(labour.getId())).isEmpty();
        noEventSent();
    }

    // Aucune ligne pour cette dépense : elle est ouverte à 0 DT, une seule fois, et les heures comptent au jour travaillé.
    @Test
    void aCostWithoutABudgetLineOpensOne() {
        UUID project = UUID.fromString("e1000000-0000-0000-0000-000000000033");
        java.time.LocalDate day = java.time.LocalDate.now().minusDays(40);
        listener.onHoursLogged(new HoursLogged(project, new BigDecimal("4"), new BigDecimal("12.50"), day), id());
        listener.onHoursLogged(new HoursLogged(project, new BigDecimal("2"), new BigDecimal("12.50"), null), id());
        List<CostEntry> found = costs.findByBudgetLineProjectId(project);
        assertThat(found).extracting(c -> c.getAmount().toPlainString()).containsExactlyInAnyOrder("50.00", "25.00");
        assertThat(found).extracting(c -> c.getBudgetLine().getId()).containsOnly(found.get(0).getBudgetLine().getId());
        assertThat(found).anyMatch(c -> c.getOccurredAt().toString().startsWith(day.toString()));
    }

    // Synchro éteinte : projection = dépensé = 185 > budget 100 -> budget.overrun-risk, écart 85.
    @Test
    void overrunIsAnnounced() {
        UUID project = UUID.fromString("e1000000-0000-0000-0000-000000000004");
        line(project, Category.LABOR, "100.00");
        listener.onHoursLogged(new HoursLogged(project, new BigDecimal("10"), new BigDecimal("18.50"), null), id());

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(rabbit).convertAndSend(eq("buildwise.events"), eq("budget.overrun-risk"), event.capture(),
                any(MessagePostProcessor.class));
        BudgetOverrunRisk risk = (BudgetOverrunRisk) event.getValue();
        assertThat(risk.projectId()).isEqualTo(project);
        assertThat(risk.budget()).isEqualByComparingTo("100");
        assertThat(risk.projection()).isEqualByComparingTo("185");
        assertThat(risk.gap()).isEqualByComparingTo("85");
    }

    // Le message réel de workforce : tous ses champs, et le nom de classe de l'émetteur dans __TypeId__.
    // Le type du paramètre du listener l'emporte, les champs non lus sont ignorés.
    @Test
    void theFullJsonOfTheContractIsRead() {
        MessageProperties props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setHeader("__TypeId__", "com.dynamika.buildwise.workforce.events.HoursLogged");
        props.setInferredArgumentType(HoursLogged.class);
        String json = "{\"projectId\":\"e1000000-0000-0000-0000-000000000005\",\"taskId\":\"" + id()
                + "\",\"workerId\":\"" + id() + "\",\"hours\":7.5,\"hourlyRate\":20}";
        Object read = converter.fromMessage(new Message(json.getBytes(StandardCharsets.UTF_8), props));
        assertThat(read).isEqualTo(new HoursLogged(UUID.fromString("e1000000-0000-0000-0000-000000000005"),
                new BigDecimal("7.5"), new BigDecimal("20"), null));
    }
}
