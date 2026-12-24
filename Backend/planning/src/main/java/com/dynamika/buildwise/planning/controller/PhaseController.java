package com.dynamika.buildwise.planning.controller;

import com.dynamika.buildwise.planning.dto.PhaseRequest;
import com.dynamika.buildwise.planning.dto.PhaseResponse;
import com.dynamika.buildwise.planning.service.IPhaseService;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/projects/{projectId}/phases")
@Tag(name = "Phases", description = "Les phases d'un chantier")
public class PhaseController {
    private final IPhaseService service;

    public PhaseController(IPhaseService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Lister les phases d'un chantier", description = "Dans l'ordre ; 404 si le chantier n'existe pas.")
    public List<PhaseResponse> findAll(@PathVariable UUID projectId) {
        return service.findAll(projectId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lire une phase", description = "404 si la phase n'est pas dans ce chantier.")
    public PhaseResponse findById(@PathVariable UUID projectId, @PathVariable UUID id) {
        return service.findById(projectId, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ajouter une phase à un chantier", description = "404 si le chantier n'existe pas.")
    public PhaseResponse create(@PathVariable UUID projectId, @Valid @RequestBody PhaseRequest request) {
        return service.create(projectId, request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier une phase")
    public PhaseResponse update(@PathVariable UUID projectId, @PathVariable UUID id,
                                @Valid @RequestBody PhaseRequest request) {
        return service.update(projectId, id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une phase", description = "Supprime aussi ses tâches.")
    public void delete(@PathVariable UUID projectId, @PathVariable UUID id) {
        service.delete(projectId, id);
    }
}
