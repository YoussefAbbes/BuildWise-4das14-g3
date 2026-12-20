package com.dynamika.buildwise.planning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Le nouvel avancement d'une tâche, en pourcentage")
public record TaskProgressRequest(@Schema(example = "60") @NotNull @Min(0) @Max(100) Integer progress) {}
