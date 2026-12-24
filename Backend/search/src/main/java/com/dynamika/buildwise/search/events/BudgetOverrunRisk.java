package com.dynamika.buildwise.search.events;

import java.math.BigDecimal;
import java.util.UUID;

/** Copy of the event published by budget (routing key "budget.overrun-risk"). */
public record BudgetOverrunRisk(UUID projectId, BigDecimal budget, BigDecimal projection, BigDecimal gap) {}
