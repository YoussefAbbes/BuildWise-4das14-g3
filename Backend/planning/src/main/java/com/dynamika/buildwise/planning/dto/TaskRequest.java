package com.dynamika.buildwise.planning.dto;

import com.dynamika.buildwise.planning.enums.Skill;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Données pour créer une tâche : elle commence à 0 %, statut TODO")
public record TaskRequest(
        @Schema(example = "90000000-0000-0000-0000-000000000002") @NotNull UUID phaseId,
        @Schema(example = "Poser le carrelage") @NotBlank String name,
        @Schema(example = "2027-03-15") @NotNull LocalDate plannedEnd,
        @Schema(example = "MASON", description = "Facultatif : le métier nécessaire.") Skill requiredSkill) {}
