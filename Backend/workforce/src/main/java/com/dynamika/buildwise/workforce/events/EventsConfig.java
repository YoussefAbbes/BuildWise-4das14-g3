package com.dynamika.buildwise.workforce.events;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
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
    public static final String TASK_DELETED_QUEUE = "workforce.task-deleted";

    @Bean
    TopicExchange buildwiseEvents() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    Queue taskDeletedQueue() {
        return new Queue(TASK_DELETED_QUEUE, true);
    }

    @Bean
    Binding taskDeletedBinding(Queue taskDeletedQueue, TopicExchange buildwiseEvents) {
        return BindingBuilder.bind(taskDeletedQueue).to(buildwiseEvents).with("task.deleted");
    }

    @Bean
    MessageConverter eventMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
