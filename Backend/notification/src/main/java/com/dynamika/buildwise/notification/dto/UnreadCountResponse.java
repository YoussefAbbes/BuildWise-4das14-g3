package com.dynamika.buildwise.notification.dto;

import java.util.UUID;

public record UnreadCountResponse(UUID userId, long unread) {}
