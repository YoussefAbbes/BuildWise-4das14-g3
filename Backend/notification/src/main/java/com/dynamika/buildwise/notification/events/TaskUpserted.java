package com.dynamika.buildwise.notification.events;

import java.time.LocalDate;
import java.util.UUID;

/** Copie locale (planning) ; sert aussi pour TaskDeleted, qui ne porte que taskId. */
public record TaskUpserted(UUID taskId, UUID projectId, String status, LocalDate plannedEnd) {}
