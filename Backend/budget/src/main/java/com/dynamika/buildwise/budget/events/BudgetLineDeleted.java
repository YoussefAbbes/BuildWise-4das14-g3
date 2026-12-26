package com.dynamika.buildwise.budget.events;

import java.util.UUID;

/** Une ligne de budget vient d'être supprimée, ses coûts avec elle. */
public record BudgetLineDeleted(UUID lineId) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "budget.line-deleted";
    }
}
