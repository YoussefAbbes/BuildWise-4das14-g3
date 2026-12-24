package com.dynamika.buildwise.search.events;

import java.math.BigDecimal;
import java.util.UUID;

/** Copy of the worker rating event published by evaluation. */
public record WorkerRated(UUID workerId, BigDecimal average) {}
