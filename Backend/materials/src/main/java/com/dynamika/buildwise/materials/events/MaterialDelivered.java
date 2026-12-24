package com.dynamika.buildwise.materials.events;

import java.math.BigDecimal;
import java.util.UUID;

/** Une commande vient de passer à DELIVERED ; cost = quantity × prix unitaire du matériau. */
public record MaterialDelivered(UUID projectId, UUID materialId, BigDecimal quantity, BigDecimal cost)
        implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "material.delivered";
    }
}
