package com.dynamika.buildwise.identity.controller;

import com.dynamika.buildwise.identity.client.KeycloakAdminClient;
import com.dynamika.buildwise.identity.client.KeycloakAuthClient;
import com.dynamika.buildwise.identity.dto.AccessRequestForm;
import com.dynamika.buildwise.identity.dto.LinkInfoResponse;
import com.dynamika.buildwise.identity.dto.LoginRequest;
import com.dynamika.buildwise.identity.dto.PasswordForgotRequest;
import com.dynamika.buildwise.identity.dto.PasswordSetRequest;
import com.dynamika.buildwise.identity.dto.RefreshRequest;
import com.dynamika.buildwise.identity.dto.TokenResponse;
import com.dynamika.buildwise.identity.exception.InvalidCredentialsException;
import com.dynamika.buildwise.identity.exception.KeycloakUnavailableException;
import com.dynamika.buildwise.identity.service.IAccessRequestService;
import com.dynamika.buildwise.identity.service.IPasswordService;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.JWTParser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.text.ParseException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// Tout ce qui se fait sans jeton. login, refresh et logout n'ont pas de couche service : identity ne fait que relayer
// vers Keycloak.
@RestController
@RequestMapping("/auth")
@Tag(name = "Auth", description = "Sans jeton : connexion par Keycloak (JWT), demande d'accès, mot de passe oublié")
public class AuthController {
    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final KeycloakAuthClient keycloak;
    private final KeycloakAdminClient accounts;
    private final IAccessRequestService requests;
    private final IPasswordService passwords;

    public AuthController(KeycloakAuthClient keycloak, KeycloakAdminClient accounts, IAccessRequestService requests,
                          IPasswordService passwords) {
        this.keycloak = keycloak;
        this.accounts = accounts;
        this.requests = requests;
        this.passwords = passwords;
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
            description = "Avec le refreshToken : nouveaux jetons sans redonner le mot de passe. 401 après /auth/logout, "
                    + "ou si le mot de passe a changé depuis la connexion.")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        TokenResponse renewed = keycloak.refresh(request.refreshToken());
        if (passwordChanged(renewed.accessToken())) {
            throw new InvalidCredentialsException("mot de passe changé, reconnectez-vous");
        }
        return renewed;
    }

    // Le jeton vient de Keycloak à l'instant : on le lit sans revérifier sa signature. Un contrôle impossible ne déconnecte personne.
    private boolean passwordChanged(String accessToken) {
        try {
            JWTClaimsSet claims = JWTParser.parse(accessToken).getJWTClaimsSet();
            return accounts.closeIfPasswordChanged(claims.getSubject(), claims.getStringClaim("sid"));
        } catch (ParseException | KeycloakUnavailableException e) {
            log.warn("date du mot de passe non vérifiée : {}", e.toString());
            return false;
        }
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Se déconnecter",
            description = "Ferme la session Keycloak : le refreshToken ne marche plus (401 sur /auth/refresh). "
                    + "L'accessToken déjà donné reste valable jusqu'à son expiration, comme tout JWT.")
    public void logout(@Valid @RequestBody RefreshRequest request) {
        keycloak.logout(request.refreshToken());
    }

    @PostMapping("/access-requests")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Demander un accès",
            description = "Un administrateur accepte ou refuse. La réponse ne dit pas si l'e-mail est déjà connu. "
                    + "429 si trop de demandes attendent déjà.")
    public Map<String, Object> requestAccess(@Valid @RequestBody AccessRequestForm request) {
        requests.submit(request);
        return Map.of();
    }

    @PostMapping("/password-links")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Mot de passe oublié",
            description = "Envoie un lien (1 h) si le compte existe. La réponse est toujours la même.")
    public Map<String, Object> forgot(@Valid @RequestBody PasswordForgotRequest request) {
        passwords.forgot(request.email());
        return Map.of();
    }

    @GetMapping("/password-links/{token}")
    @Operation(summary = "Lire un lien d'accès", description = "404 s'il est inconnu, déjà utilisé ou expiré.")
    public LinkInfoResponse link(@PathVariable String token) {
        return passwords.findLink(token);
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Choisir son mot de passe avec un lien",
            description = "Le lien ne sert qu'une fois et les sessions ouvertes sont fermées. 404 si le lien ne marche "
                    + "plus, 400 si le mot de passe est refusé (le lien reste alors utilisable).")
    public void setPassword(@Valid @RequestBody PasswordSetRequest request) {
        passwords.set(request);
    }
}
