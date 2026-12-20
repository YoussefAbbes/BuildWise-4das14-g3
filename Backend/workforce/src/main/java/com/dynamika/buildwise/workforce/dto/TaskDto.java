package com.dynamika.buildwise.workforce.dto;

import java.util.UUID;

public record TaskDto(UUID id, UUID projectId, String status) {}
