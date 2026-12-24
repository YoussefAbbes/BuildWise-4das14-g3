package com.dynamika.buildwise.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Un lien d'accès, montré une seule fois : la base n'en garde que l'empreinte")
public record LinkResponse(
        String token,
        Instant expiresAt,
        @Schema(description = "true : parti par e-mail ; false : à transmettre soi-même") boolean sent,
        String sentTo) {

    // Le toString d'un record affiche tous ses champs : le jeton ne doit jamais finir dans un log.
    @Override
    public String toString() {
        return "LinkResponse[expiresAt=" + expiresAt + ", sent=" + sent + "]";
    }
}
