package com.dynamika.buildwise.notification.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.amqp.core.Binding;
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

/**
 * RabbitMQ côté récepteur : une queue durable par événement écouté, elle garde les messages si le service est arrêté.
 * N'existe que si buildwise.events.enabled=true.
 */
@Configuration
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class EventsConfig {
    public static final String EXCHANGE = "buildwise.events";
    /** Queue de ce service pour l'événement UserRegistered (publié par identity, clé "user.registered"). */
    public static final String USER_REGISTERED_QUEUE = "notification.user-registered";
    /** Queue de ce service pour l'événement AccessRequested (publié par identity, clé "access.requested"). */
    public static final String ACCESS_REQUESTED_QUEUE = "notification.access-requested";

    // Les alertes et ce qu'il faut pour savoir qui prévenir (voir AlertEventListener).
    public static final String USER_UPSERTED_QUEUE = "notification.user-upserted";
    public static final String USER_DELETED_QUEUE = "notification.user-deleted";
    public static final String PROJECT_UPSERTED_QUEUE = "notification.project-upserted";
    public static final String PROJECT_DELETED_QUEUE = "notification.project-deleted";
    public static final String TASK_DELAYED_QUEUE = "notification.task-delayed";
    public static final String TASK_UPSERTED_QUEUE = "notification.task-upserted";
    public static final String TASK_DELETED_QUEUE = "notification.task-deleted";
    public static final String BUDGET_OVERRUN_QUEUE = "notification.budget-overrun";
    public static final String BUDGET_OVERRUN_CLEARED_QUEUE = "notification.budget-overrun-cleared";
    public static final String LOW_STOCK_QUEUE = "notification.low-stock";
    public static final String STOCK_RESTORED_QUEUE = "notification.stock-restored";
    public static final String SHORTAGE_QUEUE = "notification.material-shortage";
    public static final String SAFETY_QUEUE = "notification.worker-safety";
    public static final String SAFETY_CLEARED_QUEUE = "notification.worker-safety-cleared";

    private static final Map<String, String> ALERT_QUEUES = Map.ofEntries(
            Map.entry("user.upserted", USER_UPSERTED_QUEUE),
            Map.entry("user.deleted", USER_DELETED_QUEUE),
            Map.entry("project.upserted", PROJECT_UPSERTED_QUEUE),
            Map.entry("project.deleted", PROJECT_DELETED_QUEUE),
            Map.entry("task.delayed", TASK_DELAYED_QUEUE),
            Map.entry("task.upserted", TASK_UPSERTED_QUEUE),
            Map.entry("task.deleted", TASK_DELETED_QUEUE),
            Map.entry("budget.overrun-risk", BUDGET_OVERRUN_QUEUE),
            Map.entry("budget.overrun-cleared", BUDGET_OVERRUN_CLEARED_QUEUE),
            Map.entry("material.low-stock", LOW_STOCK_QUEUE),
            Map.entry("material.stock-restored", STOCK_RESTORED_QUEUE),
            Map.entry("material.shortage", SHORTAGE_QUEUE),
            Map.entry("worker.safety-alert", SAFETY_QUEUE),
            Map.entry("worker.safety-low", SAFETY_QUEUE),
            Map.entry("worker.safety-cleared", SAFETY_CLEARED_QUEUE));

    @Bean
    Declarables alertQueues(TopicExchange buildwiseEvents) {
        List<Declarable> all = new ArrayList<>();
        ALERT_QUEUES.forEach((key, name) -> {
            Queue queue = new Queue(name, true);
            all.add(queue);
            all.add(BindingBuilder.bind(queue).to(buildwiseEvents).with(key));
        });
        return new Declarables(all);
    }

    @Bean
    TopicExchange buildwiseEvents() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    Queue userRegisteredQueue() {
        return new Queue(USER_REGISTERED_QUEUE, true);
    }

    @Bean
    Binding userRegisteredBinding(Queue userRegisteredQueue, TopicExchange buildwiseEvents) {
        return BindingBuilder.bind(userRegisteredQueue).to(buildwiseEvents).with("user.registered");
    }

    @Bean
    Queue accessRequestedQueue() {
        return new Queue(ACCESS_REQUESTED_QUEUE, true);
    }

    @Bean
    Binding accessRequestedBinding(Queue accessRequestedQueue, TopicExchange buildwiseEvents) {
        return BindingBuilder.bind(accessRequestedQueue).to(buildwiseEvents).with("access.requested");
    }

    // les événements arrivent en JSON et sont convertis vers le type du paramètre du listener
    @Bean
    MessageConverter eventMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
