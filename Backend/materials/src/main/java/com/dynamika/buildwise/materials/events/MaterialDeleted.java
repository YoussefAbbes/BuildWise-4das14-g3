package com.dynamika.buildwise.materials.events;

import java.util.UUID;

/** Un matériau du catalogue vient d'être supprimé. search le retire de ses résultats. */
public record MaterialDeleted(UUID id) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "material.deleted";
    }
}
