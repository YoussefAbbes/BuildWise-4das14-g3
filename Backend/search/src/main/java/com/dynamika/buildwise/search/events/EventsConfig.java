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
    public static final String DELETED_QUEUE = "search.deleted";

    static final Map<String, String> QUEUES = Map.of(
            "project.deleted", DELETED_QUEUE,
            "worker.deleted", DELETED_QUEUE,
            "material.deleted", DELETED_QUEUE,
            "project.upserted", PROJECT_UPSERTED_QUEUE,
            "worker.upserted", WORKER_UPSERTED_QUEUE,
            "worker.rated", WORKER_RATED_QUEUE,
            "material.upserted", MATERIAL_UPSERTED_QUEUE,
            "task.delayed", TASK_DELAYED_QUEUE,
            "budget.overrun-risk", BUDGET_OVERRUN_RISK_QUEUE);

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
