package com.dynamika.buildwise.evaluation.events;

import com.dynamika.buildwise.evaluation.service.IScoreService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Garde à jour la copie locale du nom de l'ouvrier (WorkerScore.fullName) quand workforce le modifie.
 * N'existe que si buildwise.events.enabled=true.
 */
@Component
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class EvaluationEventListener {
    private static final Logger log = LoggerFactory.getLogger(EvaluationEventListener.class);

    private final IScoreService scores;

    public EvaluationEventListener(IScoreService scores) {
        this.scores = scores;
    }

    // Recevoir deux fois le même événement réécrit le même nom : sans effet.
    @RabbitListener(queues = EventsConfig.WORKER_UPSERTED_QUEUE)
    public void onWorkerUpserted(WorkerUpserted event) {
        if (event.workerId() == null) {
            log.warn("WorkerUpserted sans workerId, ignoré : {}", event);
            return;
        }
        scores.rename(event.workerId(), event.fullName());
    }
}
