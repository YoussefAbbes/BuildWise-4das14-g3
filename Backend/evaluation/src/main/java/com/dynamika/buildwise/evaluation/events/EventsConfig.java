package com.dynamika.buildwise.evaluation.events;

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
 * RabbitMQ des deux côtés. evaluation publie WorkerRated sur l'exchange buildwise.events (commun à tout BuildWise)
 * et y attache sa propre queue pour WorkerUpserted. Une queue durable garde les messages pendant que le service
 * est arrêté : ils sont traités à son redémarrage.
 * N'existe que si buildwise.events.enabled=true.
 */
@Configuration
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class EventsConfig {
    public static final String EXCHANGE = "buildwise.events";
    /** Queue de ce service pour l'événement WorkerUpserted (publié par workforce, clé "worker.upserted"). */
    public static final String WORKER_UPSERTED_QUEUE = "evaluation.worker-upserted";

    // durable : l'exchange survit au redémarrage de RabbitMQ ; déclaré à la première connexion
    @Bean
    TopicExchange buildwiseEvents() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    Queue workerUpsertedQueue() {
        return new Queue(WORKER_UPSERTED_QUEUE, true);
    }

    @Bean
    Binding workerUpsertedBinding(Queue workerUpsertedQueue, TopicExchange buildwiseEvents) {
        return BindingBuilder.bind(workerUpsertedQueue).to(buildwiseEvents).with("worker.upserted");
    }

    // les événements partent et arrivent en JSON ; à l'arrivée, convertis vers le type du paramètre du listener
    @Bean
    MessageConverter eventMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
