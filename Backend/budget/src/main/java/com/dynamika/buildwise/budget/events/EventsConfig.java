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
 * RabbitMQ, dans les deux sens. budget publie BudgetOverrunRisk sur
 * l'exchange commun buildwise.events, et y attache ses propres queues.
 * Une queue durable garde les messages pendant que le service est arrêté.
 * N'existe que si buildwise.events.enabled=true.
 */
@Configuration
@ConditionalOnProperty(
        name = "buildwise.events.enabled",
        havingValue = "true"
)
public class EventsConfig {

    public static final String EXCHANGE = "buildwise.events";

    /** Queue de ce service pour HoursLogged. */
    public static final String HOURS_LOGGED_QUEUE =
            "budget.hours-logged";

    /** Queue de ce service pour MaterialDelivered. */
    public static final String MATERIAL_DELIVERED_QUEUE =
            "budget.material-delivered";

    // Déclaration de l'exchange
    @Bean
    TopicExchange buildwiseEvents() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    // Queue pour les heures travaillées
    @Bean
    Queue hoursLoggedQueue() {
        return new Queue(HOURS_LOGGED_QUEUE, true);
    }

    // Association de la queue avec la clé hours.logged
    @Bean
    Binding hoursLoggedBinding(
            Queue hoursLoggedQueue,
            TopicExchange buildwiseEvents) {

        return BindingBuilder
                .bind(hoursLoggedQueue)
                .to(buildwiseEvents)
                .with("hours.logged");
    }

    // Queue pour les matériaux livrés
    @Bean
    Queue materialDeliveredQueue() {
        return new Queue(MATERIAL_DELIVERED_QUEUE, true);
    }

    // Association de la queue avec la clé material.delivered
    @Bean
    Binding materialDeliveredBinding(
            Queue materialDeliveredQueue,
            TopicExchange buildwiseEvents) {

        return BindingBuilder
                .bind(materialDeliveredQueue)
                .to(buildwiseEvents)
                .with("material.delivered");
    }

    // Conversion automatique des objets Java en JSON et inversement
    @Bean
    MessageConverter eventMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}