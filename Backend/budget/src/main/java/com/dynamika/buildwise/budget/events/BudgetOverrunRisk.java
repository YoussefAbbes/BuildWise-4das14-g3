package com.dynamika.buildwise.budget.events;

import java.math.BigDecimal;
import java.util.UUID;

/** La projection du coût final dépasse le budget du chantier ; gap = projection - budget. */
public record BudgetOverrunRisk(
        UUID projectId,
        BigDecimal budget,
        BigDecimal projection,
        BigDecimal gap
) implements BuildwiseEvent {

    @Override
    public String eventName() {
        return "budget.overrun-risk";
    }
}