package com.dynamika.buildwise.search.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class EventsConfig {
    public static final String EXCHANGE = "buildwise.events";
    public static final String PROJECT_UPSERTED_QUEUE = "search.project-upserted";
    public static final String WORKER_UPSERTED_QUEUE = "search.worker-upserted";
    public static final String WORKER_RATED_QUEUE = "search.worker-rated";
    public static final String MATERIAL_UPSERTED_QUEUE = "search.material-upserted";
    public static final String TASK_DELAYED_QUEUE = "search.task-delayed";
    public static final String BUDGET_OVERRUN_RISK_QUEUE = "search.budget-overrun-risk";
    public static final String TASK_UPSERTED_QUEUE = "search.task-upserted";
    public static final String TASK_DELETED_QUEUE = "search.task-deleted";
    public static final String PROJECT_DELETED_QUEUE = "search.project-deleted";
    public static final String WORKER_DELETED_QUEUE = "search.worker-deleted";
    public static final String MATERIAL_DELETED_QUEUE = "search.material-deleted";
    public static final String BUDGET_LINE_UPSERTED_QUEUE = "search.budget-line-upserted";
    public static final String BUDGET_LINE_DELETED_QUEUE = "search.budget-line-deleted";
    public static final String BUDGET_COST_UPSERTED_QUEUE = "search.budget-cost-upserted";
    public static final String BUDGET_COST_DELETED_QUEUE = "search.budget-cost-deleted";

    public static final String BUDGET_OVERRUN_CLEARED_QUEUE = "search.budget-overrun-cleared";
    public static final String MATERIAL_LOW_STOCK_QUEUE = "search.material-low-stock";
    public static final String MATERIAL_STOCK_RESTORED_QUEUE = "search.material-stock-restored";
    public static final String WORKER_SAFETY_QUEUE = "search.worker-safety";
    public static final String WORKER_SAFETY_CLEARED_QUEUE = "search.worker-safety-cleared";

    static final Map<String, String> QUEUES = Map.ofEntries(
            Map.entry("project.upserted", PROJECT_UPSERTED_QUEUE),
            Map.entry("worker.upserted", WORKER_UPSERTED_QUEUE),
            Map.entry("worker.rated", WORKER_RATED_QUEUE),
            Map.entry("material.upserted", MATERIAL_UPSERTED_QUEUE),
            Map.entry("task.delayed", TASK_DELAYED_QUEUE),
            Map.entry("budget.overrun-risk", BUDGET_OVERRUN_RISK_QUEUE),
            Map.entry("task.upserted", TASK_UPSERTED_QUEUE),
            Map.entry("task.deleted", TASK_DELETED_QUEUE),
            Map.entry("project.deleted", PROJECT_DELETED_QUEUE),
            Map.entry("worker.deleted", WORKER_DELETED_QUEUE),
            Map.entry("material.deleted", MATERIAL_DELETED_QUEUE),
            Map.entry("budget.line-upserted", BUDGET_LINE_UPSERTED_QUEUE),
            Map.entry("budget.line-deleted", BUDGET_LINE_DELETED_QUEUE),
            Map.entry("budget.cost-upserted", BUDGET_COST_UPSERTED_QUEUE),
            Map.entry("budget.cost-deleted", BUDGET_COST_DELETED_QUEUE),
            Map.entry("budget.overrun-cleared", BUDGET_OVERRUN_CLEARED_QUEUE),
            Map.entry("material.low-stock", MATERIAL_LOW_STOCK_QUEUE),
            Map.entry("material.stock-restored", MATERIAL_STOCK_RESTORED_QUEUE),
            Map.entry("worker.safety-alert", WORKER_SAFETY_QUEUE),
            Map.entry("worker.safety-low", WORKER_SAFETY_QUEUE),
            Map.entry("worker.safety-cleared", WORKER_SAFETY_CLEARED_QUEUE));

    @Bean
    TopicExchange buildwiseEvents() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    Declarables searchQueues(TopicExchange buildwiseEvents) {
        List<Declarable> all = new ArrayList<>();
        QUEUES.forEach((key, name) -> {
            Queue queue = new Queue(name, true);
            all.add(queue);
            all.add(BindingBuilder.bind(queue).to(buildwiseEvents).with(key));
        });
        return new Declarables(all);
    }

    @Bean
    MessageConverter eventMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
