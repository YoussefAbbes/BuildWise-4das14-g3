package com.dynamika.buildwise.budget.events;

import com.dynamika.buildwise.budget.enums.CostSource;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Un coût vient d'être ajouté ou modifié, à la main ou par un événement. */
public record BudgetCostUpserted(UUID costId, UUID lineId, CostSource source, BigDecimal amount, Instant occurredAt)
        implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "budget.cost-upserted";
    }
}
