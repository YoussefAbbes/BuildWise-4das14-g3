package com.dynamika.buildwise.budget.events;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Copie locale de l'événement publié par materials,
 * avec les seuls champs lus ici ; cost = quantité × prix.
 */
public record MaterialDelivered(
        UUID projectId,
        BigDecimal cost
) {}