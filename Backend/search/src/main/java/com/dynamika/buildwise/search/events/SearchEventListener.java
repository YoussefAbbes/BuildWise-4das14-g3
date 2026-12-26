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
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class SearchEventListener {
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
    }

    @RabbitListener(queues = EventsConfig.TASK_DELETED_QUEUE)
    public void onTaskDeleted(TaskDeleted e) {
        if (e.taskId() == null) {
            ignored(e);
            return;
        }
        search.deleteByField(SearchType.TASKS, "id", e.taskId());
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

    @RabbitListener(queues = EventsConfig.TASK_DELAYED_QUEUE)
    public void onTaskDelayed(TaskDelayed e, @Header(name = AmqpHeaders.MESSAGE_ID, required = false) String messageId) {
        if (e.projectId() == null || e.taskId() == null) {
            ignored(e);
            return;
        }
        ProjectDoc project = findProject(e.projectId(), e);
        if (project == null) {
            return;
        }
        search.save(SearchType.ALERTS, new AlertDoc(alertId(messageId, e), project.companyId(), project.id(), project.name(),
                AlertKind.TASK_DELAY, "Tâche " + e.taskId() + " en retard de " + e.daysLate() + " jour(s)"));
    }

    @RabbitListener(queues = EventsConfig.BUDGET_OVERRUN_RISK_QUEUE)
    public void onBudgetOverrunRisk(BudgetOverrunRisk e,
            @Header(name = AmqpHeaders.MESSAGE_ID, required = false) String messageId) {
        if (e.projectId() == null) {
            ignored(e);
            return;
        }
        ProjectDoc project = findProject(e.projectId(), e);
        if (project == null) {
            return;
        }
        search.save(SearchType.ALERTS, new AlertDoc(alertId(messageId, e), project.companyId(), project.id(), project.name(),
                AlertKind.BUDGET_OVERRUN, "Dépassement de budget prévu : projection " + e.projection()
                        + " pour un budget de " + e.budget() + " (écart " + e.gap() + ")"));
    }

    static UUID alertId(String messageId, Object event) {
        String source = messageId != null ? messageId : event.toString();
        return UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8));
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
