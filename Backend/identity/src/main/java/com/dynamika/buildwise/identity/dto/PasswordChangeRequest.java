package com.dynamika.buildwise.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Changer son propre mot de passe")
public record PasswordChangeRequest(
        @Schema(format = "password") @NotBlank String currentPassword,
        @Schema(example = "motdepasse8", format = "password") @NotBlank @Size(min = 8) String newPassword) {
    @Override
    public String toString() {
        return "PasswordChangeRequest[...]";
    }
}
