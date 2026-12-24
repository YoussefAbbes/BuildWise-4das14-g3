package com.dynamika.buildwise.planning.dto;

import com.dynamika.buildwise.planning.enums.ProjectStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Données pour créer ou modifier un chantier")
public record ProjectRequest(
        @Schema(example = "c0000000-0000-0000-0000-000000000001") @NotNull UUID companyId,
        @Schema(example = "Villa Sidi Bou Saïd") @NotBlank String name,
        @Schema(example = "12 rue Hédi Zarrouk, Sidi Bou Saïd") @NotBlank String address,
        @Schema(example = "2027-01-11") @NotNull LocalDate startDate,
        @Schema(example = "2027-09-30") @NotNull LocalDate endDate,
        @Schema(example = "PLANNED", description = "Facultatif : PLANNED à la création, inchangé à la modification.")
        ProjectStatus status) {

    // Règle sur deux champs : l'erreur 400 la donne sous le nom "datesInOrder".
    @Schema(hidden = true)
    @AssertTrue(message = "la date de fin ne peut pas précéder la date de début")
    public boolean isDatesInOrder() {
        return startDate == null || endDate == null || !endDate.isBefore(startDate);
    }
}
