package com.dynamika.buildwise.evaluation.events;

import java.math.BigDecimal;
import java.util.UUID;

/** La note d'un ouvrier vient d'être recalculée. Plus aucun avis : moyenne 0 et nombre 0. */
public record WorkerRated(UUID workerId, BigDecimal average, int count) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "worker.rated";
    }
}
