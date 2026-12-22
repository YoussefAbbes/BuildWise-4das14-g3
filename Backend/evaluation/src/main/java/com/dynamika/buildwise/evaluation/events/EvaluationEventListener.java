package com.dynamika.buildwise.evaluation.events;

import com.dynamika.buildwise.evaluation.service.IScoreService;
import com.dynamika.buildwise.evaluation.service.KnownWorkerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Garde à jour les copies locales de l'ouvrier (WorkerScore.fullName et KnownWorker) quand workforce le modifie.
 * N'existe que si buildwise.events.enabled=true.
 */
@Component
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class EvaluationEventListener {
    private static final Logger log = LoggerFactory.getLogger(EvaluationEventListener.class);

    private final IScoreService scores;
    private final KnownWorkerService known;

    public EvaluationEventListener(IScoreService scores, KnownWorkerService known) {
        this.scores = scores;
        this.known = known;
    }

    // Recevoir deux fois le même événement réécrit les mêmes valeurs : sans effet.
    @RabbitListener(queues = EventsConfig.WORKER_UPSERTED_QUEUE)
    public void onWorkerUpserted(WorkerUpserted event) {
        if (event.workerId() == null) {
            log.warn("WorkerUpserted sans workerId, ignoré : {}", event);
            return;
        }
        scores.rename(event.workerId(), event.fullName());
        known.remember(event.workerId(), event.fullName(), event.companyId());
    }
}
