package com.dynamika.buildwise.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Se connecter avec son e-mail et son mot de passe Keycloak")
public record LoginRequest(
        @Schema(example = "chef.projet@buildwise.tn") @Email @NotBlank String email,
        @Schema(example = "buildwise", format = "password") @NotBlank String password) {

    // Le toString d'un record affiche tous ses champs : le mot de passe ne doit jamais finir dans un log.
    @Override
    public String toString() {
        return "LoginRequest[email=" + email + "]";
    }
}
