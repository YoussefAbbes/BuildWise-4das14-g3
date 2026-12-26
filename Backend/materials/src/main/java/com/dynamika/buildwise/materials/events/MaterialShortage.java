package com.dynamika.buildwise.materials.events;

import java.math.BigDecimal;
import java.util.UUID;

/** Un manque vient d'être signalé sur une ligne de stock ; missing = la quantité manquante. */
public record MaterialShortage(UUID projectId, UUID materialId, String name, String unit, BigDecimal missing) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "material.shortage";
    }
}
