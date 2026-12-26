package com.dynamika.buildwise.budget.events;

import com.dynamika.buildwise.budget.enums.CostSource;
import com.dynamika.buildwise.budget.service.IBudgetLineService;
import com.dynamika.buildwise.budget.service.ICostEntryService;
import java.math.BigDecimal;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * Transforme les événements reçus en coûts réels, puis vérifie la projection du chantier.
 * L'id du message (posé par l'EventRelay de l'émetteur) devient l'eventId du coût :
 * un message reçu deux fois n'est compté qu'une fois.
 * N'existe que si buildwise.events.enabled=true.
 */
@Component
@ConditionalOnProperty(
        name = "buildwise.events.enabled",
        havingValue = "true"
)
public class BudgetEventListener {

    private static final Logger log =
            LoggerFactory.getLogger(BudgetEventListener.class);

    private final ICostEntryService costs;
    private final IBudgetLineService budget;

    public BudgetEventListener(
            ICostEntryService costs,
            IBudgetLineService budget) {
        this.costs = costs;
        this.budget = budget;
    }

    // Coût de main-d'œuvre = heures × taux horaire
    @RabbitListener(queues = EventsConfig.HOURS_LOGGED_QUEUE)
    public void onHoursLogged(
            HoursLogged event,
            @Header(name = AmqpHeaders.MESSAGE_ID, required = false)
            String messageId) {

        if (event.hours() == null || event.hourlyRate() == null) {
            log.warn("HoursLogged sans heures ou sans taux, ignoré : {}", event);
            return;
        }

        record(
                messageId,
                event.projectId(),
                CostSource.LABOR,
                event.hours().multiply(event.hourlyRate()),
                event
        );
    }

    @RabbitListener(queues = EventsConfig.MATERIAL_DELIVERED_QUEUE)
    public void onMaterialDelivered(
            MaterialDelivered event,
            @Header(name = AmqpHeaders.MESSAGE_ID, required = false)
            String messageId) {

        record(
                messageId,
                event.projectId(),
                CostSource.MATERIAL,
                event.cost(),
                event
        );
    }

    private void record(
            String messageId,
            UUID projectId,
            CostSource source,
            BigDecimal amount,
            Object event) {

        UUID eventId = parse(messageId);

        if (eventId == null || projectId == null
                || amount == null || amount.signum() <= 0) {

            log.warn(
                    "événement sans id de message, sans chantier ou sans montant positif, ignoré : {} ({})",
                    event,
                    messageId
            );
            return;
        }

        // Coût enregistré d'abord, projection ensuite.
        // Un échec de Planning ne l'annule pas.
        if (costs.addFromEvent(eventId, projectId, source, amount)) {
            budget.checkOverrun(projectId);
        }
    }

    private static UUID parse(String messageId) {
        try {
            return messageId == null
                    ? null
                    : UUID.fromString(messageId);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}