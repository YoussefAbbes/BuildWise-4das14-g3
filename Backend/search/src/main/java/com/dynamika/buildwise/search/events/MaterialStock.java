package com.dynamika.buildwise.search.events;

import java.math.BigDecimal;
import java.util.UUID;

/** Copy of materials' low-stock event; stock-restored carries only the two ids. */
public record MaterialStock(UUID projectId, UUID materialId, String name, String unit, BigDecimal quantity, BigDecimal threshold) {}
