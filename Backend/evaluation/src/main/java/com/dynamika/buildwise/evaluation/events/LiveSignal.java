package com.dynamika.buildwise.evaluation.events;

import java.util.UUID;

/** Ce que les écrans ont besoin de savoir d'un événement : quel ouvrier, et la note de sécurité pour une alerte. */
public record LiveSignal(UUID workerId, Integer mark) {}
