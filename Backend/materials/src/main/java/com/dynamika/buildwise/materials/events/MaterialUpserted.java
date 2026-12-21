package com.dynamika.buildwise.materials.events;

import java.util.UUID;

/** Un matériau du catalogue vient d'être créé ou modifié. */
public record MaterialUpserted(UUID materialId, String name) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "material.upserted";
    }
}
