package com.dynamika.buildwise.materials.events;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ côté émetteur. Un seul exchange pour tout BuildWise : chaque service qui veut un événement y attache
 * sa propre queue, donc un même événement arrive chez tous ceux qui l'écoutent.
 * N'existe que si buildwise.events.enabled=true.
 */
@Configuration
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class EventsConfig {
    public static final String EXCHANGE = "buildwise.events";

    // durable : l'exchange survit au redémarrage de RabbitMQ ; déclaré à la première connexion
    @Bean
    TopicExchange buildwiseEvents() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    // les événements partent en JSON, lisible par n'importe quel service
    @Bean
    MessageConverter eventMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
