package com.dynamika.buildwise.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// role est un texte et non un Role : tout le monde peut appeler cette route, et ADMIN ne se demande pas.
@Schema(description = "Une demande d'accès, envoyée sans être connecté")
public record AccessRequestForm(
        @Schema(example = "Carthage Travaux") @NotBlank @Size(max = 255) String companyName,
        @Schema(example = "Bizerte") @NotBlank @Size(max = 255) String city,
        @Schema(example = "Nadia Achats") @NotBlank @Size(max = 255) String fullName,
        @Schema(example = "nadia@example.com") @Email @NotBlank @Size(max = 255) String email,
        @Schema(example = "PURCHASING_MANAGER") @NotNull
        @Pattern(regexp = "PROJECT_MANAGER|SITE_MANAGER|PURCHASING_MANAGER|EXECUTIVE",
                message = "rôle inconnu ou qui ne se demande pas") String role,
        @Schema(example = "Nous commençons un chantier en mars.") @Size(max = 500) String message) {}
