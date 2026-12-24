package com.dynamika.buildwise.identity.dto;

import com.dynamika.buildwise.identity.enums.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Schema(description = "Données pour inscrire un utilisateur ; le mot de passe part dans Keycloak, il n'est pas gardé ici")
public record RegistrationRequest(
        @Schema(example = "achats@buildwise.tn") @Email @NotBlank String email,
        @Schema(example = "Nadia Achats") @NotBlank String fullName,
        @Schema(example = "motdepasse8", format = "password") @NotBlank @Size(min = 8) String password,
        @Schema(example = "PURCHASING_MANAGER") @NotNull Role role,
        @Schema(example = "c0000000-0000-0000-0000-000000000001") @NotNull UUID companyId) {

    // Le toString d'un record affiche tous ses champs : le mot de passe ne doit jamais finir dans un log.
    @Override
    public String toString() {
        return "RegistrationRequest[email=" + email + "]";
    }
}
