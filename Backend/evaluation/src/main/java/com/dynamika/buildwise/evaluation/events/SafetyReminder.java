package com.dynamika.buildwise.evaluation.events;

import java.util.UUID;

/** Rappel, tous les quarts d'heure : le dernier avis de cet ouvrier a une note de sécurité basse. Les écrans ne l'écoutent pas (voir SafetyAlert). */
public record SafetyReminder(UUID reviewId, UUID workerId, String fullName, UUID companyId, UUID projectId, int mark) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "worker.safety-low";
    }
}
