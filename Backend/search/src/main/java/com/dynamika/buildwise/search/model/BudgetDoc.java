package com.dynamika.buildwise.search.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Ligne de budget ou dépense réelle, index budgets")
public record BudgetDoc(
        @NotNull UUID id,
        @NotBlank String companyId,
        @NotNull UUID projectId,
        @NotBlank String project,
        @NotBlank String recordType,
        @NotBlank String category,
        @NotNull BigDecimal amount,
        String source,
        String description,
        Instant occurredAt,
        UUID budgetLineId) {}
