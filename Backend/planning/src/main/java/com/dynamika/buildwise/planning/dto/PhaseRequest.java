package com.dynamika.buildwise.planning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Une phase d'un chantier (le chantier vient du chemin)")
public record PhaseRequest(
        @Schema(example = "Finitions") @NotBlank String name,
        @Schema(example = "3", description = "Rang dans le chantier, à partir de 1.") @NotNull @Min(1) Integer position) {}
