package com.dynamika.buildwise.planning.dto;

import com.dynamika.buildwise.planning.enums.Skill;
import com.dynamika.buildwise.planning.enums.TaskStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

@Schema(description = "Modification complète d'une tâche (elle reste dans sa phase)")
public record TaskUpdateRequest(
        @Schema(example = "Poser le carrelage") @NotBlank String name,
        @Schema(example = "2027-03-22") @NotNull LocalDate plannedEnd,
        @Schema(example = "MASON") Skill requiredSkill,
        @Schema(example = "0") @NotNull @Min(0) @Max(100) Integer progress,
        @Schema(example = "BLOCKED") @NotNull TaskStatus status) {}
