package com.dynamika.buildwise.search.events;

import com.dynamika.buildwise.search.enums.AlertKind;
import com.dynamika.buildwise.search.enums.SearchType;
import com.dynamika.buildwise.search.exception.NotFoundException;
import com.dynamika.buildwise.search.model.AlertDoc;
import com.dynamika.buildwise.search.model.BudgetDoc;
import com.dynamika.buildwise.search.model.MaterialDoc;
import com.dynamika.buildwise.search.model.ProjectDoc;
import com.dynamika.buildwise.search.model.TaskDoc;
import com.dynamika.buildwise.search.model.WorkerDoc;
import com.dynamika.buildwise.search.service.ISearchService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class SearchEventListener {
    private static final String CANCELLED = "CANCELLED";
    private static final Logger log = LoggerFactory.getLogger(SearchEventListener.class);

    private final ISearchService search;

    public SearchEventListener(ISearchService search) {
        this.search = search;
    }

    @RabbitListener(queues = EventsConfig.PROJECT_UPSERTED_QUEUE)
    public void onProjectUpserted(ProjectUpserted e) {
        if (e.projectId() == null || e.companyId() == null || e.companyId().isBlank()) {
            ignored(e);
            return;
        }
        search.save(SearchType.PROJECTS, new ProjectDoc(e.projectId(), e.companyId(), e.name(), e.status()));
        // Budgets et alertes gardent une copie du nom ; les tâches sont réannoncées par planning.
        search.renameProject(SearchType.BUDGETS, e.projectId(), e.name());
        search.renameProject(SearchType.ALERTS, e.projectId(), e.name());
        if (CANCELLED.equals(e.status())) {
            search.deleteByField(SearchType.ALERTS, "projectId", e.projectId());
        }
    }

    @RabbitListener(queues = EventsConfig.PROJECT_DELETED_QUEUE)
    public void onProjectDeleted(ProjectDeleted e) {
        if (e.projectId() == null) {
            ignored(e);
            return;
        }
        search.deleteByField(SearchType.PROJECTS, "id", e.projectId());
        search.deleteByField(SearchType.TASKS, "projectId", e.projectId());
        search.deleteByField(SearchType.BUDGETS, "projectId", e.projectId());
        search.deleteByField(SearchType.ALERTS, "projectId", e.projectId());
    }

    @RabbitListener(queues = EventsConfig.TASK_UPSERTED_QUEUE)
    public void onTaskUpserted(TaskUpserted e) {
        if (e.taskId() == null || e.projectId() == null || e.companyId() == null || e.companyId().isBlank()) {
            ignored(e);
            return;
        }
        search.save(SearchType.TASKS, new TaskDoc(e.taskId(), e.companyId(), e.projectId(),
                e.projectName(), e.name(), e.status(), e.requiredSkill(), e.plannedEnd(), e.progress()));
        if ("DONE".equals(e.status()) || e.plannedEnd() != null && !e.plannedEnd().isBefore(LocalDate.now())) {
            clear("task:" + e.taskId());
        }
    }

    @RabbitListener(queues = EventsConfig.TASK_DELETED_QUEUE)
    public void onTaskDeleted(TaskDeleted e) {
        if (e.taskId() == null) {
            ignored(e);
            return;
        }
        search.deleteByField(SearchType.TASKS, "id", e.taskId());
        clear("task:" + e.taskId());
    }

    @RabbitListener(queues = EventsConfig.WORKER_UPSERTED_QUEUE)
    public void onWorkerUpserted(WorkerUpserted e) {
        if (e.workerId() == null || e.companyId() == null || e.companyId().isBlank()) {
            ignored(e);
            return;
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("id", e.workerId());
        fields.put("fullName", e.fullName());
        fields.put("skills", e.skills());
        fields.put("companyId", e.companyId());
        search.update(SearchType.WORKERS, fields);
    }

    @RabbitListener(queues = EventsConfig.WORKER_RATED_QUEUE)
    public void onWorkerRated(WorkerRated e) {
        if (e.workerId() == null) {
            ignored(e);
            return;
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("id", e.workerId());
        fields.put("score", e.average());
        search.update(SearchType.WORKERS, fields);
    }

    @RabbitListener(queues = EventsConfig.WORKER_DELETED_QUEUE)
    public void onWorkerDeleted(WorkerDeleted e) {
        if (e.workerId() == null) {
            ignored(e);
            return;
        }
        search.deleteByField(SearchType.WORKERS, "id", e.workerId());
        clear("safety:" + e.workerId());
    }

    @RabbitListener(queues = EventsConfig.MATERIAL_UPSERTED_QUEUE)
    public void onMaterialUpserted(MaterialUpserted e) {
        if (e.materialId() == null) {
            ignored(e);
            return;
        }
        search.save(SearchType.MATERIALS, new MaterialDoc(e.materialId(), e.name()));
    }

    @RabbitListener(queues = EventsConfig.MATERIAL_DELETED_QUEUE)
    public void onMaterialDeleted(MaterialDeleted e) {
        if (e.materialId() == null) {
            ignored(e);
            return;
        }
        search.deleteByField(SearchType.MATERIALS, "id", e.materialId());
    }

    @RabbitListener(queues = EventsConfig.BUDGET_LINE_UPSERTED_QUEUE)
    public void onBudgetLineUpserted(BudgetLineUpserted e) {
        if (e.lineId() == null || e.projectId() == null || e.category() == null || e.amount() == null) {
            ignored(e);
            return;
        }
        ProjectDoc project = findProject(e.projectId(), e);
        if (project == null) {
            return;
        }
        search.save(SearchType.BUDGETS, new BudgetDoc(e.lineId(), project.companyId(), e.projectId(), project.name(),
                "BUDGET_LINE", e.category(), e.amount(), null,
                "Budget prévu " + e.category(), null, e.lineId()));
    }

    @RabbitListener(queues = EventsConfig.BUDGET_LINE_DELETED_QUEUE)
    public void onBudgetLineDeleted(BudgetLineDeleted e) {
        if (e.lineId() == null) {
            ignored(e);
            return;
        }
        search.deleteByField(SearchType.BUDGETS, "id", e.lineId());
        search.deleteByField(SearchType.BUDGETS, "budgetLineId", e.lineId());
    }

    @RabbitListener(queues = EventsConfig.BUDGET_COST_UPSERTED_QUEUE)
    public void onBudgetCostUpserted(BudgetCostUpserted e) {
        if (e.costId() == null || e.lineId() == null || e.source() == null || e.amount() == null) {
            ignored(e);
            return;
        }
        Object existing;
        try {
            existing = search.find(SearchType.BUDGETS, e.lineId());
        } catch (NotFoundException missingLine) {
            log.warn("coût {} reçu avant sa ligne de budget {}", e.costId(), e.lineId());
            return;
        }
        BudgetDoc line = (BudgetDoc) existing;
        String category = line.category();
        search.save(SearchType.BUDGETS, new BudgetDoc(e.costId(), line.companyId(), line.projectId(), line.project(),
                "COST", category, e.amount(), e.source(),
                "Dépense " + category + " " + e.source(), e.occurredAt(), e.lineId()));
    }

    @RabbitListener(queues = EventsConfig.BUDGET_COST_DELETED_QUEUE)
    public void onBudgetCostDeleted(BudgetCostDeleted e) {
        if (e.costId() == null) {
            ignored(e);
            return;
        }
        search.deleteByField(SearchType.BUDGETS, "id", e.costId());
    }

    // Une alerte par problème : son id vient du sujet, donc la redire la remplace, et la fin du problème la retire.
    @RabbitListener(queues = EventsConfig.TASK_DELAYED_QUEUE)
    public void onTaskDelayed(TaskDelayed e) {
        if (e.projectId() == null || e.taskId() == null) {
            ignored(e);
            return;
        }
        alert("task:" + e.taskId(), e.projectId(), AlertKind.TASK_DELAY,
                (e.taskName() == null ? "Tâche " + e.taskId() : "« " + e.taskName() + " »") + " en retard de " + e.daysLate()
                        + (e.daysLate() > 1 ? " jours" : " jour"), e);
    }

    @RabbitListener(queues = EventsConfig.BUDGET_OVERRUN_RISK_QUEUE)
    public void onBudgetOverrunRisk(BudgetOverrunRisk e) {
        if (e.projectId() == null) {
            ignored(e);
            return;
        }
        alert("budget:" + e.projectId(), e.projectId(), AlertKind.BUDGET_OVERRUN,
                "coût final estimé à " + number(e.projection()) + " DT pour un budget de " + number(e.budget()) + " DT", e);
    }

    @RabbitListener(queues = EventsConfig.BUDGET_OVERRUN_CLEARED_QUEUE)
    public void onBudgetOverrunCleared(BudgetOverrunCleared e) {
        clear("budget:" + e.projectId());
    }

    @RabbitListener(queues = EventsConfig.MATERIAL_LOW_STOCK_QUEUE)
    public void onLowStock(MaterialStock e) {
        if (e.projectId() == null || e.materialId() == null) {
            ignored(e);
            return;
        }
        alert("stock:" + e.projectId() + ":" + e.materialId(), e.projectId(), AlertKind.MATERIAL_SHORTAGE, e.name()
                + " sous le seuil : " + quantity(e.quantity(), e.unit()) + " pour " + number(e.threshold()), e);
    }

    @RabbitListener(queues = EventsConfig.MATERIAL_STOCK_RESTORED_QUEUE)
    public void onStockRestored(MaterialStock e) {
        clear("stock:" + e.projectId() + ":" + e.materialId());
    }

    @RabbitListener(queues = EventsConfig.WORKER_SAFETY_QUEUE)
    public void onWorkerSafety(WorkerSafety e) {
        if (e.projectId() == null || e.workerId() == null) {
            ignored(e);
            return;
        }
        alert("safety:" + e.workerId(), e.projectId(), AlertKind.WORKER_SAFETY,
                (e.fullName() == null ? "Un ouvrier" : e.fullName()) + " : " + e.mark() + " sur 5 en sécurité", e);
    }

    @RabbitListener(queues = EventsConfig.WORKER_SAFETY_CLEARED_QUEUE)
    public void onWorkerSafetyCleared(WorkerSafety e) {
        clear("safety:" + e.workerId());
    }

    // Comme dans les notifications : « 140 sacs », « 3 sacs 50 kg », mais « 0,8 barre » et « 12 m³ ».
    static String quantity(BigDecimal n, String unit) {
        String word = unit == null ? "" : unit;
        if (n != null && n.compareTo(BigDecimal.valueOf(2)) >= 0) {
            word = word.replaceFirst("^(\\p{L}{2,}[\\p{L}&&[^sxz]])(?= |$)", "$1s");
        }
        return (number(n) + " " + word).strip();
    }

    private static String number(BigDecimal n) {
        return n == null ? "?" : NumberFormat.getNumberInstance(Locale.FRANCE).format(n.setScale(2, RoundingMode.HALF_UP));
    }

    private void alert(String subject, UUID projectId, AlertKind kind, String detail, Object event) {
        ProjectDoc project = findProject(projectId, event);
        if (project != null && !CANCELLED.equals(project.status())) {
            search.save(SearchType.ALERTS,
                    new AlertDoc(alertId(subject), project.companyId(), project.id(), project.name(), kind, detail));
        }
    }

    private void clear(String subject) {
        search.deleteByField(SearchType.ALERTS, "id", alertId(subject));
    }

    static UUID alertId(String subject) {
        return UUID.nameUUIDFromBytes(subject.getBytes(StandardCharsets.UTF_8));
    }

    private ProjectDoc findProject(UUID projectId, Object event) {
        try {
            return (ProjectDoc) search.find(SearchType.PROJECTS, projectId);
        } catch (NotFoundException missingProject) {
            log.warn("{} ignoré, chantier {} pas encore indexé", event.getClass().getSimpleName(), projectId);
            return null;
        }
    }

    private static void ignored(Object event) {
        log.warn("{} sans id, ignoré : {}", event.getClass().getSimpleName(), event);
    }
}
