package com.dynamika.buildwise.search.events;

import java.math.BigDecimal;
import java.util.UUID;

public record BudgetLineUpserted(UUID lineId, UUID projectId, String category, BigDecimal amount) {}
