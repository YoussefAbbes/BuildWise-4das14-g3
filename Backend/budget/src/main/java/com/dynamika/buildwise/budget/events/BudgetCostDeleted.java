package com.dynamika.buildwise.budget.events;

import java.util.UUID;

/** Un coût vient d'être supprimé. */
public record BudgetCostDeleted(UUID costId) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "budget.cost-deleted";
    }
}
