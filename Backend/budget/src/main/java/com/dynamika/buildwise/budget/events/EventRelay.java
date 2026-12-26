package com.dynamika.buildwise.budget.events;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Transmet à RabbitMQ les événements annoncés par les services.
 * N'existe que si buildwise.events.enabled=true.
 */
@Component
@ConditionalOnProperty(
        name = "buildwise.events.enabled",
        havingValue = "true"
)
public class EventRelay {

    private static final Logger log =
            LoggerFactory.getLogger(EventRelay.class);

    private final RabbitTemplate rabbit;

    public EventRelay(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    // Après le commit : un événement ne part jamais pour une écriture annulée.
    // fallbackExecution : part aussi quand la méthode appelante n'a pas de transaction.
    // Envoi direct, sans outbox. RabbitMQ éteint = événement perdu (noté dans le log).
    @TransactionalEventListener(fallbackExecution = true)
    public void relay(BuildwiseEvent event) {

        try {
            // Le nom de l'événement sert de clé de routage dans l'exchange.
            rabbit.convertAndSend(
                    EventsConfig.EXCHANGE,
                    event.eventName(),
                    event,
                    message -> {
                        // Un identifiant unique par message.
                        message.getMessageProperties()
                                .setMessageId(UUID.randomUUID().toString());
                        return message;
                    }
            );

        } catch (RuntimeException e) {
            // Publier ne doit jamais faire échouer la requête :
            // l'écriture est déjà enregistrée.
            log.warn(
                    "événement {} non publié : {}",
                    event.eventName(),
                    e.toString()
            );
        }
    }
}