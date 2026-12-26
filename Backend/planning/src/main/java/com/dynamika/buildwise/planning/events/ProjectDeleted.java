package com.dynamika.buildwise.planning.events;

import java.util.UUID;

/** Un chantier vient d'être supprimé. search le retire de ses résultats. */
public record ProjectDeleted(UUID id) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "project.deleted";
    }
}
