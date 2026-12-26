package com.dynamika.buildwise.search.events;

import java.util.UUID;

/** Copy of budget's event: the projected cost fits the budget again. */
public record BudgetOverrunCleared(UUID projectId) {}
