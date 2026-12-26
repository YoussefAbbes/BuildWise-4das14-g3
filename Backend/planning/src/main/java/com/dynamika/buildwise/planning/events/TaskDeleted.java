package com.dynamika.buildwise.planning.events;

import java.util.UUID;

/** Une tâche vient d'être supprimée. */
public record TaskDeleted(UUID taskId) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "task.deleted";
    }
}
