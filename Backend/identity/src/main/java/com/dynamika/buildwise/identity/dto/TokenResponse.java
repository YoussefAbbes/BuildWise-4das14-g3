package com.dynamika.buildwise.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Jetons Keycloak : accessToken dans « Authorize » de Swagger (en-tête Authorization: Bearer)")
public record TokenResponse(
        String accessToken,
        String refreshToken,
        @Schema(description = "durée de vie de l'accessToken, en secondes", example = "900") long expiresIn,
        @Schema(example = "Bearer") String tokenType) {
}
