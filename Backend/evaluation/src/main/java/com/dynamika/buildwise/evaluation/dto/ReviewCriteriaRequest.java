package com.dynamika.buildwise.evaluation.dto;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

// List<Object> et non List<Integer> : Jackson transformerait 4.5 ou "4" en 4 sans rien dire. FiveMarks n'accepte que
// de vrais entiers.
@Schema(description = "Qualité, délais, sécurité, autonomie, esprit d'équipe : cinq notes de 1 à 5, dans cet ordre")
public record ReviewCriteriaRequest(
        @ArraySchema(schema = @Schema(implementation = Integer.class, example = "4", minimum = "1", maximum = "5"),
                minItems = 5, maxItems = 5)
        @FiveMarks List<Object> marks) {}
