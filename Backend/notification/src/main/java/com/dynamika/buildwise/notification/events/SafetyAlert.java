package com.dynamika.buildwise.notification.events;

import java.util.UUID;

/** Copie locale (evaluation) : une note de sécurité basse, à l'instant ou en rappel. */
public record SafetyAlert(UUID reviewId, UUID workerId, String fullName, UUID companyId, UUID projectId, Integer mark) {}
