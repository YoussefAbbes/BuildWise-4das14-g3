package com.dynamika.buildwise.evaluation.dto;

import java.util.List;
import java.util.UUID;

public record ReviewCriteriaResponse(UUID reviewId, List<Integer> marks) {}
