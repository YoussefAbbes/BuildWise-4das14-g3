package com.dynamika.buildwise.identity.dto;

import com.dynamika.buildwise.identity.enums.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Schema(description = "Modification d'un utilisateur (l'e-mail, son identifiant de connexion, ne change pas)")
public record UserUpdateRequest(
        @Schema(example = "Salma Ben Projet") @NotBlank String fullName,
        @Schema(example = "EXECUTIVE") @NotNull Role role,
        @Schema(example = "c0000000-0000-0000-0000-000000000001") @NotNull UUID companyId) {}
