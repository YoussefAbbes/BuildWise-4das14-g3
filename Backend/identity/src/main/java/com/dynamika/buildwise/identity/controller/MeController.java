package com.dynamika.buildwise.identity.controller;

import com.dynamika.buildwise.identity.dto.MeUpdateRequest;
import com.dynamika.buildwise.identity.dto.PasswordChangeRequest;
import com.dynamika.buildwise.identity.dto.UserResponse;
import com.dynamika.buildwise.identity.service.IPasswordService;
import com.dynamika.buildwise.identity.service.IUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me")
@Tag(name = "Me", description = "L'utilisateur connecté")
public class MeController {
    private final IUserService service;
    private final IPasswordService passwords;

    public MeController(IUserService service, IPasswordService passwords) {
        this.service = service;
        this.passwords = passwords;
    }

    // Le champ "sub" du jeton est l'id du compte Keycloak.
    @GetMapping
    @SecurityRequirement(name = "bearer")
    @Operation(summary = "Lire son propre profil",
            description = "401 sans jeton valide, 404 si aucun profil ne correspond au compte.")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return service.findByKeycloakId(jwt.getSubject());
    }

    @PutMapping
    @SecurityRequirement(name = "bearer")
    @Operation(summary = "Modifier son propre profil",
            description = "Son nom (aussi dans Keycloak) et son adresse personnelle ; contactEmail null l'efface.")
    public UserResponse update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody MeUpdateRequest request) {
        return service.updateMe(jwt.getSubject(), request);
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = "bearer")
    @Operation(summary = "Changer son mot de passe",
            description = "403 si le mot de passe actuel est faux, 400 si le nouveau a moins de 8 caractères.")
    public void changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PasswordChangeRequest request) {
        passwords.change(jwt.getSubject(), request);
    }
}
