package com.dynamika.buildwise.identity.controller;

import com.dynamika.buildwise.identity.dto.RegistrationRequest;
import com.dynamika.buildwise.identity.dto.UserResponse;
import com.dynamika.buildwise.identity.service.IUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/registrations")
@Tag(name = "Registrations", description = "L'inscription d'un utilisateur")
public class RegistrationController {
    private final IUserService service;

    public RegistrationController(IUserService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Inscrire un utilisateur",
            description = "Crée son compte Keycloak et son profil. 404 si l'entreprise n'existe pas, 409 si l'e-mail "
                    + "est déjà utilisé, 503 si Keycloak est indisponible.")
    public UserResponse register(@Valid @RequestBody RegistrationRequest request) {
        return service.register(request);
    }
}
