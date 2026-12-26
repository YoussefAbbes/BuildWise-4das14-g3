package com.dynamika.buildwise.search.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BudgetCostUpserted(UUID costId, UUID lineId, String source, BigDecimal amount, Instant occurredAt) {}
