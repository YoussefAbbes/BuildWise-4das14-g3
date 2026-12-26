package com.dynamika.buildwise.search.events;

import java.util.UUID;

/** Copy of evaluation's safety events; safety-cleared carries only workerId. */
public record WorkerSafety(UUID workerId, String fullName, UUID projectId, Integer mark) {}
