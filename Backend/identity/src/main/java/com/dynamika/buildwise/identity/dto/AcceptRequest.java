package com.dynamika.buildwise.identity.dto;

import com.dynamika.buildwise.identity.enums.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Schema(description = "Accepter une demande : l'administrateur confirme le rôle et l'entreprise")
public record AcceptRequest(
        @Schema(example = "PURCHASING_MANAGER") @NotNull Role role,
        @Schema(description = "null : l'entreprise du nom demandé, créée si elle n'existe pas") UUID companyId) {}
