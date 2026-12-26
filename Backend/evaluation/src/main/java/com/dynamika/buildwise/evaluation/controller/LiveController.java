package com.dynamika.buildwise.evaluation.controller;

import com.dynamika.buildwise.evaluation.security.CompanyScope;
import com.dynamika.buildwise.evaluation.service.LiveUpdates;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/reviews")
@Tag(name = "Live", description = "Les avis en direct")
public class LiveController {
    private static final Duration LONGEST = Duration.ofMinutes(30);

    private final LiveUpdates live;
    private final CompanyScope scope;

    public LiveController(LiveUpdates live, CompanyScope scope) {
        this.live = live;
        this.scope = scope;
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Suivre les avis en direct",
            description = "Réponse qui reste ouverte (SSE) : un signal à chaque avis enregistré, une alerte quand la note"
                    + " de sécurité est de 1 ou 2. Se ferme quand le jeton expire.")
    public SseEmitter stream(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token, HttpServletResponse response) {
        response.setHeader("X-Accel-Buffering", "no");   // nginx transmet chaque signal sans attendre
        return live.open(scope.companyId(), life(token));
    }

    // Un jeton n'est contrôlé qu'à l'ouverture : la réponse ne doit pas lui survivre.
    private static Duration life(Jwt token) {
        if (token == null || token.getExpiresAt() == null) {
            return LONGEST;
        }
        long left = Duration.between(Instant.now(), token.getExpiresAt()).toSeconds();
        return Duration.ofSeconds(Math.max(1, Math.min(left, LONGEST.toSeconds())));
    }
}
