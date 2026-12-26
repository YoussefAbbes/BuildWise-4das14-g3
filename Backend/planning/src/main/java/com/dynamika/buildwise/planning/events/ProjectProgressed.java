package com.dynamika.buildwise.planning.events;

import java.util.UUID;

/** L'avancement d'un chantier, en %. budget s'en sert pour estimer le coût final. */
public record ProjectProgressed(UUID projectId, int progress) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "project.progress";
    }
}
