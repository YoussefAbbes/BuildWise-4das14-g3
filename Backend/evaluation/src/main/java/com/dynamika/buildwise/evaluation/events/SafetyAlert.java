package com.dynamika.buildwise.evaluation.events;

import java.util.UUID;

/**
 * Un ouvrier vient de recevoir une note de sécurité basse. fullName et companyId : la copie locale (KnownWorker),
 * null si l'ouvrier n'y est pas encore.
 */
public record SafetyAlert(UUID reviewId, UUID workerId, String fullName, UUID companyId, UUID projectId, int mark)
        implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "worker.safety-alert";
    }
}
