package com.dynamika.buildwise.search.events;

import com.dynamika.buildwise.search.enums.AlertKind;
import com.dynamika.buildwise.search.enums.SearchType;
import com.dynamika.buildwise.search.exception.NotFoundException;
import com.dynamika.buildwise.search.model.AlertDoc;
import com.dynamika.buildwise.search.model.MaterialDoc;
import com.dynamika.buildwise.search.model.ProjectDoc;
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

    @RabbitListener(queues = EventsConfig.MATERIAL_UPSERTED_QUEUE)
    public void onMaterialUpserted(MaterialUpserted e) {
        if (e.materialId() == null) {
            ignored(e);
            return;
        }
        search.save(SearchType.MATERIALS, new MaterialDoc(e.materialId(), e.name()));
    }

    @RabbitListener(queues = EventsConfig.DELETED_QUEUE)
    public void onDeleted(Deleted e, @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String eventName) {
        SearchType type = SearchType.fromIndex(eventName.replace(".deleted", "s")).orElse(null);
        if (e.id() == null || type == null) {
            ignored(e);
            return;
        }
        search.delete(type, e.id());
    }

    @RabbitListener(queues = EventsConfig.TASK_DELAYED_QUEUE)
    public void onTaskDelayed(TaskDelayed e, @Header(name = AmqpHeaders.MESSAGE_ID, required = false) String messageId) {
        if (e.projectId() == null || e.taskId() == null) {
            ignored(e);
            return;
        }
        search.save(SearchType.ALERTS, new AlertDoc(alertId(messageId, e), projectName(e.projectId()),
                AlertKind.TASK_DELAY, "Tâche " + e.taskId() + " en retard de " + e.daysLate() + " jour(s)"));
    }

    @RabbitListener(queues = EventsConfig.BUDGET_OVERRUN_RISK_QUEUE)
    public void onBudgetOverrunRisk(BudgetOverrunRisk e,
            @Header(name = AmqpHeaders.MESSAGE_ID, required = false) String messageId) {
        if (e.projectId() == null) {
            ignored(e);
            return;
        }
        search.save(SearchType.ALERTS, new AlertDoc(alertId(messageId, e), projectName(e.projectId()),
                AlertKind.BUDGET_OVERRUN, "Dépassement de budget prévu : projection " + e.projection()
                        + " pour un budget de " + e.budget() + " (écart " + e.gap() + ")"));
    }

    static UUID alertId(String messageId, Object event) {
        String source = messageId != null ? messageId : event.toString();
        return UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8));
    }

    private String projectName(UUID projectId) {
        try {
            String name = ((ProjectDoc) search.find(SearchType.PROJECTS, projectId)).name();
            return name != null ? name : projectId.toString();
        } catch (NotFoundException notIndexed) {
            return projectId.toString();
        }
    }

    private static void ignored(Object event) {
        log.warn("{} sans id, ignoré : {}", event.getClass().getSimpleName(), event);
    }
}
