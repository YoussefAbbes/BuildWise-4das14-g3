package com.dynamika.buildwise.notification.events;

import java.math.BigDecimal;
import java.util.UUID;

/** Copie locale (budget) : BudgetOverrunRisk, et BudgetOverrunCleared qui ne porte que projectId. */
public record BudgetOverrun(UUID projectId, BigDecimal budget, BigDecimal projection) {}
