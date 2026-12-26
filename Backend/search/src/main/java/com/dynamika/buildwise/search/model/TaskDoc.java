package com.dynamika.buildwise.search.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Tâche d'un chantier, index tasks")
public record TaskDoc(
        @NotNull UUID id,
        @NotBlank String companyId,
        @NotNull UUID projectId,
        @NotBlank String project,
        @NotBlank String name,
        @NotBlank String status,
        @NotBlank String requiredSkill,
        @NotNull LocalDate plannedEnd,
        int progress) {}
