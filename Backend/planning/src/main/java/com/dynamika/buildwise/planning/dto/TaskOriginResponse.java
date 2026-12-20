package com.dynamika.buildwise.planning.dto;

import java.time.Instant;
import java.util.UUID;

public record TaskOriginResponse(UUID taskId, String createdBy, Instant createdAt) {}
