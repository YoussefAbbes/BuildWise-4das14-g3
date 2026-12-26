package com.dynamika.buildwise.notification.events;

import java.math.BigDecimal;
import java.util.UUID;

/** Copie locale (materials) : stock bas (quantity, threshold), stock rétabli, ou pénurie signalée (missing). */
public record MaterialAlert(UUID projectId, UUID materialId, String name, String unit, BigDecimal quantity, BigDecimal threshold,
                            BigDecimal missing) {}
