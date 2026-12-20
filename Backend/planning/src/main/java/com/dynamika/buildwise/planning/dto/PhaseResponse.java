package com.dynamika.buildwise.planning.dto;

import java.util.UUID;

public record PhaseResponse(UUID id, UUID projectId, String name, int position) {}
