package com.dynamika.buildwise.notification.events;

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
 * RabbitMQ côté récepteur. L'exchange buildwise.events est commun à tout BuildWise ; notification y attache
 * ses propres queues (une par événement écouté). Une queue durable garde les messages pendant que le service
 * est arrêté : ils sont traités à son redémarrage.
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
