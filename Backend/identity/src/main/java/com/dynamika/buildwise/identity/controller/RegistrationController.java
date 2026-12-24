package com.dynamika.buildwise.identity.controller;

import com.dynamika.buildwise.identity.dto.AcceptRequest;
import com.dynamika.buildwise.identity.dto.AcceptedResponse;
import com.dynamika.buildwise.identity.dto.AccessRequestResponse;
import com.dynamika.buildwise.identity.dto.RegistrationRequest;
import com.dynamika.buildwise.identity.dto.UserResponse;
import com.dynamika.buildwise.identity.enums.AccessRequestStatus;
import com.dynamika.buildwise.identity.service.IAccessRequestService;
import com.dynamika.buildwise.identity.service.IUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/registrations")
@Tag(name = "Registrations", description = "L'inscription d'un utilisateur et les demandes d'accès")
public class RegistrationController {
    private final IUserService service;
    private final IAccessRequestService requests;

    public RegistrationController(IUserService service, IAccessRequestService requests) {
        this.service = service;
        this.requests = requests;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Inscrire un utilisateur",
            description = "Crée son compte Keycloak et son profil. Sans mot de passe, demander ensuite un lien : "
                    + "POST /users/{id}/access-link. 404 si l'entreprise n'existe pas, 409 si l'e-mail "
                    + "est déjà utilisé, 503 si Keycloak est indisponible.")
    public UserResponse register(@Valid @RequestBody RegistrationRequest request) {
        return service.register(request);
    }

    @GetMapping("/requests")
    @Operation(summary = "Lister les demandes d'accès", description = "Les plus récentes d'abord ; status est facultatif.")
    public List<AccessRequestResponse> requests(@RequestParam(required = false) AccessRequestStatus status) {
        return requests.findAll(status);
    }

    @PostMapping("/requests/{id}/acceptance")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Accepter une demande",
            description = "Crée le compte et un lien de 72 h pour choisir le mot de passe. companyId null : l'entreprise "
                    + "de ce nom, créée si elle n'existe pas. 409 si la demande est déjà décidée ou l'e-mail déjà utilisé.")
    public ResponseEntity<AcceptedResponse> accept(@PathVariable UUID id, @Valid @RequestBody AcceptRequest request) {
        AcceptedResponse accepted = requests.accept(id, request);
        return ResponseEntity.created(URI.create("/users/" + accepted.user().id())).body(accepted);
    }

    @PostMapping("/requests/{id}/refusal")
    @Operation(summary = "Refuser une demande", description = "409 si elle est déjà décidée.")
    public AccessRequestResponse refuse(@PathVariable UUID id) {
        return requests.refuse(id);
    }
}
