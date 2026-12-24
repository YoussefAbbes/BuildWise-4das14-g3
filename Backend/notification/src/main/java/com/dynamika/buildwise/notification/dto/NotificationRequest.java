package com.dynamika.buildwise.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Schema(description = "Un message pour un utilisateur (envoyé par un autre service, plus tard par un listener RabbitMQ)")
public record NotificationRequest(
        @Schema(example = "10000000-0000-0000-0000-000000000002") @NotNull UUID userId,
        @Schema(example = "BUDGET_OVERRUN_RISK") @NotBlank @Size(max = 50) String type,
        @Schema(example = "Budget bientôt dépassé") @NotBlank @Size(max = 120) String title,
        @Schema(example = "Le projet Résidence Les Jasmins a consommé 92 % de son budget.") @Size(max = 1000) String message) {}
