package com.dynamika.buildwise.budget.events;

import java.util.UUID;

/** Le coût final estimé de ce chantier tient de nouveau dans son budget. */
public record BudgetOverrunCleared(UUID projectId) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "budget.overrun-cleared";
    }
}
