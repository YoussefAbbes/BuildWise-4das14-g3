package com.dynamika.buildwise.materials.events;

import java.util.UUID;

/** Ce stock n'est plus sous son seuil, ou sa ligne n'existe plus. */
public record MaterialStockRestored(UUID projectId, UUID materialId) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "material.stock-restored";
    }
}
