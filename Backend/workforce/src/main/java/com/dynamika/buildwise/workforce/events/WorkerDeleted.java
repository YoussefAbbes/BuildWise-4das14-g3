package com.dynamika.buildwise.workforce.events;

import java.util.UUID;

/** Un ouvrier vient d'être supprimé. search le retire de ses résultats. */
public record WorkerDeleted(UUID workerId) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "worker.deleted";
    }
}
