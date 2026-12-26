package com.dynamika.buildwise.search.events;

import java.util.UUID;

/** Copy of the event published by planning (routing key "task.delayed"). */
public record TaskDelayed(UUID projectId, UUID taskId, String taskName, Integer daysLate) {}
