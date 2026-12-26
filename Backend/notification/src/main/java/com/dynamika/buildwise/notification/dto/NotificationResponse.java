package com.dynamika.buildwise.notification.dto;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(UUID id, UUID userId, String type, String title, String message, boolean read,
                                   UUID subjectId, Instant createdAt) {}
