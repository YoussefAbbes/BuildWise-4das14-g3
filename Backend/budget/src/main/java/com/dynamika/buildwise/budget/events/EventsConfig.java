package com.dynamika.buildwise.budget.events;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ, dans les deux sens. budget publie BudgetOverrunRisk sur l'exchange commun buildwise.events, et y attache
 * ses propres queues (une par événement écouté). Une queue durable garde les messages pendant que le service est
 * arrêté : ils sont traités à son redémarrage.
 * N'existe que si buildwise.events.enabled=true.
 */
@Configuration
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class EventsConfig {
    public static final String EXCHANGE = "buildwise.events";
    /** Queue de ce service pour HoursLogged (publié par workforce, clé "hours.logged"). */
    public static final String HOURS_LOGGED_QUEUE = "budget.hours-logged";
    /** Queue de ce service pour MaterialDelivered (publié par materials, clé "material.delivered"). */
    public static final String MATERIAL_DELIVERED_QUEUE = "budget.material-delivered";

    /** Queue de ce service pour ProjectProgressed (publié par planning, clé "project.progress"). */
    public static final String PROJECT_PROGRESS_QUEUE = "budget.project-progress";

    // durable : l'exchange survit au redémarrage de RabbitMQ ; déclaré à la première connexion
    @Bean
    TopicExchange buildwiseEvents() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    Queue hoursLoggedQueue() {
        return new Queue(HOURS_LOGGED_QUEUE, true);
    }

    @Bean
    Binding hoursLoggedBinding(Queue hoursLoggedQueue, TopicExchange buildwiseEvents) {
        return BindingBuilder.bind(hoursLoggedQueue).to(buildwiseEvents).with("hours.logged");
    }

    @Bean
    Queue materialDeliveredQueue() {
        return new Queue(MATERIAL_DELIVERED_QUEUE, true);
    }

    @Bean
    Binding materialDeliveredBinding(Queue materialDeliveredQueue, TopicExchange buildwiseEvents) {
        return BindingBuilder.bind(materialDeliveredQueue).to(buildwiseEvents).with("material.delivered");
    }

    @Bean
    Queue projectProgressQueue() {
        return new Queue(PROJECT_PROGRESS_QUEUE, true);
    }

    @Bean
    Binding projectProgressBinding(Queue projectProgressQueue, TopicExchange buildwiseEvents) {
        return BindingBuilder.bind(projectProgressQueue).to(buildwiseEvents).with("project.progress");
    }

    // JSON dans les deux sens : à l'envoi, et à la réception vers le type du paramètre du listener
    @Bean
    MessageConverter eventMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
