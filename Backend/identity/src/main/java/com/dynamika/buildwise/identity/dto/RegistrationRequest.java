package com.dynamika.buildwise.identity.dto;

import com.dynamika.buildwise.identity.enums.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Schema(description = "Données pour inscrire un utilisateur ; le mot de passe part dans Keycloak, il n'est pas gardé ici. "
        + "Sans mot de passe : la personne choisit le sien par un lien (POST /users/{id}/access-link)")
public record RegistrationRequest(
        @Schema(example = "achats@buildwise.tn") @Email @NotBlank String email,
        @Schema(example = "Nadia Achats") @NotBlank String fullName,
        @Schema(example = "motdepasse8", format = "password") @Size(min = 8)
        @Pattern(regexp = "(?s).*\\S.*", message = "must not be blank") String password,
        @Schema(example = "PURCHASING_MANAGER") @NotNull Role role,
        @Schema(example = "c0000000-0000-0000-0000-000000000001") @NotNull UUID companyId,
        @Schema(description = "où écrire à la personne, si son e-mail de connexion n'a pas de boîte aux lettres",
                example = "nadia@example.com") @Email @Size(max = 255) String contactEmail) {

    // Le toString d'un record affiche tous ses champs : le mot de passe ne doit jamais finir dans un log.
    @Override
    public String toString() {
        return "RegistrationRequest[email=" + email + "]";
    }
}
