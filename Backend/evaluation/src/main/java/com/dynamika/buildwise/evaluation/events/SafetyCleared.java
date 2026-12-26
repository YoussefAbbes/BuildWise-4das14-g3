package com.dynamika.buildwise.evaluation.events;

import java.util.UUID;

/** Le dernier avis de cet ouvrier n'a plus une note de sécurité basse. */
public record SafetyCleared(UUID workerId) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "worker.safety-cleared";
    }
}
