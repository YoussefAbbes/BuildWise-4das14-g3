package com.dynamika.buildwise.planning.events;

import java.util.UUID;

/** Une tâche non terminée a dépassé sa date de fin prévue. */
public record TaskDelayed(UUID projectId, UUID taskId, String taskName, long daysLate) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "task.delayed";
    }
}
