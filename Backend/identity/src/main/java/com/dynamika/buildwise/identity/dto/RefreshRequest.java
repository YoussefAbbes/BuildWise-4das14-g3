package com.dynamika.buildwise.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Le refreshToken rendu par /auth/login (ou /auth/refresh)")
public record RefreshRequest(@NotBlank String refreshToken) {
    @Override
    public String toString() {
        return "RefreshRequest[...]";
    }
}
