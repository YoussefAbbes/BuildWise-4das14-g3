package com.dynamika.buildwise.identity.controller;

import com.dynamika.buildwise.identity.client.KeycloakAuthClient;
import com.dynamika.buildwise.identity.dto.LoginRequest;
import com.dynamika.buildwise.identity.dto.RefreshRequest;
import com.dynamika.buildwise.identity.dto.TokenResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// ponytail: pas de couche service, identity ne fait que relayer vers Keycloak (aucune règle métier ici).
@RestController
@RequestMapping("/auth")
@Tag(name = "Auth", description = "Connexion par Keycloak : obtenir, renouveler et fermer une session (JWT)")
public class AuthController {
    private final KeycloakAuthClient keycloak;

    public AuthController(KeycloakAuthClient keycloak) {
        this.keycloak = keycloak;
    }

    @PostMapping("/login")
    @Operation(summary = "Se connecter",
            description = "Rend un accessToken (JWT, 15 min) et un refreshToken. Coller l'accessToken dans « Authorize » "
                    + "puis essayer GET /me. 401 si l'e-mail ou le mot de passe est faux, 503 si Keycloak est éteint.")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return keycloak.login(request.email(), request.password());
    }

    @PostMapping("/refresh")
    @Operation(summary = "Renouveler l'accessToken",
            description = "Avec le refreshToken : nouveaux jetons sans redonner le mot de passe. 401 après /auth/logout.")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return keycloak.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Se déconnecter",
            description = "Ferme la session Keycloak : le refreshToken ne marche plus (401 sur /auth/refresh). "
                    + "L'accessToken déjà donné reste valable jusqu'à son expiration, comme tout JWT.")
    public void logout(@Valid @RequestBody RefreshRequest request) {
        keycloak.logout(request.refreshToken());
    }
}
