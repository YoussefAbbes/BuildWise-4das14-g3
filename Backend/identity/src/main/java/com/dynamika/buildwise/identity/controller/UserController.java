package com.dynamika.buildwise.identity.controller;

import com.dynamika.buildwise.identity.dto.LinkResponse;
import com.dynamika.buildwise.identity.dto.UserResponse;
import com.dynamika.buildwise.identity.dto.UserUpdateRequest;
import com.dynamika.buildwise.identity.service.IPasswordService;
import com.dynamika.buildwise.identity.service.IUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// Pas de POST /users ici : un utilisateur se crée par POST /registrations.
@RestController
@RequestMapping("/users")
@Tag(name = "Users", description = "Les profils des utilisateurs")
public class UserController {
    private final IUserService service;
    private final IPasswordService passwords;

    public UserController(IUserService service, IPasswordService passwords) {
        this.service = service;
        this.passwords = passwords;
    }

    @GetMapping
    @Operation(summary = "Lister les utilisateurs", description = "Avec companyId : ceux d'une seule entreprise.")
    public List<UserResponse> findAll(@RequestParam(required = false) UUID companyId) {
        return service.findAll(companyId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lire un utilisateur", description = "404 si l'utilisateur n'existe pas.")
    public UserResponse findById(@PathVariable UUID id) {
        return service.findById(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un utilisateur",
            description = "Son compte Keycloak d'abord, son profil ensuite. 503 si Keycloak est indisponible.")
    public UserResponse update(@PathVariable UUID id, @Valid @RequestBody UserUpdateRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/access-link")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Donner un nouveau lien d'accès",
            description = "Le lien sert une fois, pour choisir un mot de passe, et annule le précédent. 72 h pour un "
                    + "compte jamais ouvert, 1 h pour un mot de passe oublié, 24 h si on ne sait pas. sent=false : "
                    + "rien n'est parti par e-mail, l'administrateur le transmet lui-même.")
    public LinkResponse accessLink(@PathVariable UUID id) {
        return passwords.newLink(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un utilisateur",
            description = "Supprime son compte Keycloak et son profil. 503 si Keycloak est indisponible.")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
