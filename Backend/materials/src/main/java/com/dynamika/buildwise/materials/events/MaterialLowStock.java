package com.dynamika.buildwise.materials.events;

import java.math.BigDecimal;
import java.util.UUID;

/** Un stock de chantier est passé sous son seuil d'alerte. */
public record MaterialLowStock(UUID projectId, UUID materialId, String name, String unit, BigDecimal quantity,
                               BigDecimal threshold) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "material.low-stock";
    }
}
