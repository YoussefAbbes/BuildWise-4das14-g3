package com.dynamika.buildwise.notification.events;

import java.util.UUID;

/** Copie locale (planning) : une tâche a dépassé sa date de fin. */
public record TaskDelayed(UUID projectId, UUID taskId, String taskName, Integer daysLate) {}
