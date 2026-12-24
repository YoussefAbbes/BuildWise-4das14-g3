package com.dynamika.buildwise.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Modifier son propre profil (le rôle et l'entreprise se changent chez l'administrateur)")
public record MeUpdateRequest(
        @Schema(example = "Salma Ben Projet") @NotBlank @Size(max = 255) String fullName,
        @Schema(description = "adresse personnelle ; null l'efface", example = "salma@example.com")
        @Email @Size(max = 255) String contactEmail) {}
