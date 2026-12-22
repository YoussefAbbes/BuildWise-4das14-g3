package com.dynamika.buildwise.evaluation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(description = "Un avis proposé, jamais enregistré : le chef de chantier le vérifie et l'envoie lui-même")
public record ReviewDraft(
        @Schema(description = "null : ouvrier non reconnu") UUID workerId,
        @Schema(description = "Qualité, délais, sécurité, autonomie, propreté ; null : la phrase n'en parle pas")
        List<Integer> marks,
        String comment) {}
