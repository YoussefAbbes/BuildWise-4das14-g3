package com.dynamika.buildwise.evaluation.events;

import com.dynamika.buildwise.evaluation.service.LiveUpdates;
import org.springframework.amqp.core.ExchangeTypes;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * Les avis enregistrés par l'autre instance d'evaluation, pour les écrans branchés sur celle-ci.
 * @Queue sans nom : une queue par instance, supprimée quand elle s'arrête. Avec une queue commune, chaque message
 * n'arriverait qu'à une seule des deux.
 * N'existe que si buildwise.events.enabled=true.
 */
@Component
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class LiveEventListener {
    private final LiveUpdates live;

    public LiveEventListener(LiveUpdates live) {
        this.live = live;
    }

    @RabbitListener(bindings = @QueueBinding(value = @Queue,
            exchange = @Exchange(name = EventsConfig.EXCHANGE, type = ExchangeTypes.TOPIC),
            key = {"worker.rated", "review.criteria-saved", "worker.safety-alert"}))
    public void onReviewChanged(@Payload LiveSignal signal,
                                @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String eventName,
                                @Header(name = AmqpHeaders.APP_ID, required = false) String sender) {
        // nos propres événements : LiveUpdates les a déjà transmis sans passer par RabbitMQ
        if (!EventRelay.INSTANCE.equals(sender)) {
            live.push(eventName, signal);
        }
    }
}
