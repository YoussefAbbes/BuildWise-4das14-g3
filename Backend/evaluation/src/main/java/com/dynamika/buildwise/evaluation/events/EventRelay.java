package com.dynamika.buildwise.evaluation.events;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Transmet à RabbitMQ les événements annoncés par les services. N'existe que si buildwise.events.enabled=true :
 * sinon personne n'écoute publishEvent(...) et rien ne se passe.
 */
@Component
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class EventRelay {
    private static final Logger log = LoggerFactory.getLogger(EventRelay.class);

    /** Cette instance du service : LiveEventListener reconnaît ainsi ses propres messages. */
    static final String INSTANCE = UUID.randomUUID().toString();

    private final RabbitTemplate rabbit;

    public EventRelay(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    // Après le commit : un événement ne part jamais pour une écriture annulée.
    // fallbackExecution : part aussi quand la méthode appelante n'a pas de transaction.
    // ponytail: envoi direct, sans outbox. RabbitMQ éteint = événement perdu (noté dans le log) ;
    // passer à une table outbox si un événement manqué devient grave.
    @TransactionalEventListener(fallbackExecution = true)
    public void relay(BuildwiseEvent event) {
        try {
            // le nom de l'événement sert de clé de routage dans l'exchange
            rabbit.convertAndSend(EventsConfig.EXCHANGE, event.eventName(), event, message -> {
                // un identifiant par message : un service qui le reçoit deux fois peut le reconnaître
                message.getMessageProperties().setMessageId(UUID.randomUUID().toString());
                message.getMessageProperties().setAppId(INSTANCE);
                return message;
            });
        } catch (RuntimeException e) {
            // publier ne doit jamais faire échouer la requête : l'écriture est déjà enregistrée
            log.warn("événement {} non publié : {}", event.eventName(), e.toString());
        }
    }
}
