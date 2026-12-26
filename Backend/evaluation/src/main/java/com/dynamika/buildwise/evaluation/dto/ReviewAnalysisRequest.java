package com.dynamika.buildwise.evaluation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

@Schema(description = "Une phrase du chef de chantier, et les ouvriers dont elle peut parler")
public record ReviewAnalysisRequest(
        @Schema(example = "Ali a fini le mur à temps, travail propre, mais il ne portait pas son casque")
        @NotBlank @Size(max = 2000) String text,
        @NotEmpty @Size(max = 300) List<@Valid @NotNull Candidate> workers) {

    public record Candidate(
            @Schema(example = "a0000000-0000-0000-0000-000000000001") @NotNull UUID id,
            @Schema(example = "Ali Ben Salah") @NotBlank @Size(max = 120) String fullName) {}
}
