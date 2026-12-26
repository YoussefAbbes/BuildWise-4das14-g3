package com.dynamika.buildwise.budget.events;

import com.dynamika.buildwise.budget.enums.Category;
import java.math.BigDecimal;
import java.util.UUID;

/** Une ligne de budget vient d'être créée ou modifiée ; search en garde une copie. */
public record BudgetLineUpserted(UUID lineId, UUID projectId, Category category, BigDecimal amount)
        implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "budget.line-upserted";
    }
}
