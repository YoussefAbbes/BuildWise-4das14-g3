package com.dynamika.buildwise.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Données pour créer ou modifier une entreprise")
public record CompanyRequest(
        @Schema(example = "Carthage Travaux") @NotBlank String name,
        @Schema(example = "Bizerte") @NotBlank String city) {}
