package com.dynamika.buildwise.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Choisir son mot de passe avec le jeton d'un lien d'accès")
public record PasswordSetRequest(
        @NotBlank String token,
        @Schema(example = "motdepasse8", format = "password") @NotBlank @Size(min = 8) String password) {
    @Override
    public String toString() {
        return "PasswordSetRequest[...]";
    }
}
