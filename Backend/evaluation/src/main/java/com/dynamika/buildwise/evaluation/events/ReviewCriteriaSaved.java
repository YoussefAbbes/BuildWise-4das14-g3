package com.dynamika.buildwise.evaluation.events;

import java.util.UUID;

/** Les cinq critères d'un avis viennent d'être enregistrés : ils arrivent après l'avis, dans un second appel. */
public record ReviewCriteriaSaved(UUID reviewId, UUID workerId) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "review.criteria-saved";
    }
}
