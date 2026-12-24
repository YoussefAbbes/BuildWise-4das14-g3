package com.dynamika.buildwise.workforce.events;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@ConditionalOnProperty(prefix = "buildwise.events", name = "enabled", havingValue = "true")
public class EventRelay {
    private static final Logger log = LoggerFactory.getLogger(EventRelay.class);

    private final RabbitTemplate rabbit;

    public EventRelay(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void relay(BuildwiseEvent event) {
        try {
            rabbit.convertAndSend(EventsConfig.EXCHANGE, event.eventName(), event, message -> {
                message.getMessageProperties().setMessageId(UUID.randomUUID().toString());
                return message;
            });
        } catch (RuntimeException e) {
            log.warn("événement {} non publié : {}", event.eventName(), e.toString());
        }
    }
}
