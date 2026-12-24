package com.dynamika.buildwise.identity.controller;

import com.dynamika.buildwise.identity.dto.UserResponse;
import com.dynamika.buildwise.identity.dto.UserUpdateRequest;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// Pas de POST ici : un utilisateur se crée par POST /registrations.
@RestController
@RequestMapping("/users")
@Tag(name = "Users", description = "Les profils des utilisateurs")
public class UserController {
    private final IUserService service;

    public UserController(IUserService service) {
        this.service = service;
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

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un utilisateur",
            description = "Supprime son compte Keycloak et son profil. 503 si Keycloak est indisponible.")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
