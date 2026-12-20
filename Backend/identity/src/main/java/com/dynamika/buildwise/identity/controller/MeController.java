package com.dynamika.buildwise.identity.controller;

import com.dynamika.buildwise.identity.dto.UserResponse;
import com.dynamika.buildwise.identity.service.IUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me")
@Tag(name = "Me", description = "L'utilisateur connecté")
public class MeController {
    private final IUserService service;

    public MeController(IUserService service) {
        this.service = service;
    }

    // Le champ "sub" du jeton est l'id du compte Keycloak.
    @GetMapping
    @SecurityRequirement(name = "bearer")
    @Operation(summary = "Lire son propre profil",
            description = "401 sans jeton valide, 404 si aucun profil ne correspond au compte.")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return service.findByKeycloakId(jwt.getSubject());
    }
}
