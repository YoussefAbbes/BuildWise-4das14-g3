package com.dynamika.buildwise.planning.controller;

import com.dynamika.buildwise.planning.dto.TaskProgressRequest;
import com.dynamika.buildwise.planning.dto.TaskRequest;
import com.dynamika.buildwise.planning.dto.TaskResponse;
import com.dynamika.buildwise.planning.dto.TaskUpdateRequest;
import com.dynamika.buildwise.planning.service.ITaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Tasks", description = "Les tâches et leur avancement")
public class TaskController {
    private final ITaskService service;

    public TaskController(ITaskService service) {
        this.service = service;
    }

    @GetMapping("/tasks")
    @Operation(summary = "Lister les tâches", description = "Avec phaseId : celles d'une seule phase.")
    public List<TaskResponse> findAll(@RequestParam(required = false) UUID phaseId) {
        return service.findAll(phaseId);
    }

    @GetMapping("/projects/{projectId}/tasks")
    @Operation(summary = "Lister les tâches d'un chantier",
            description = "Dans l'ordre des phases ; 404 si le chantier n'existe pas.")
    public List<TaskResponse> findByProject(@PathVariable UUID projectId) {
        return service.findByProject(projectId);
    }

    // Appelé par workforce (la tâche existe-t-elle, est-elle ouverte ?) : route et réponse ne changent pas.
    @GetMapping("/tasks/{id}")
    @Operation(summary = "Lire une tâche", description = "404 si la tâche n'existe pas.")
    public TaskResponse findById(@PathVariable UUID id) {
        return service.findById(id);
    }

    @PostMapping("/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer une tâche dans une phase", description = "404 si la phase n'existe pas.")
    public TaskResponse create(@Valid @RequestBody TaskRequest request) {
        return service.create(request);
    }

    @PutMapping("/tasks/{id}")
    @Operation(summary = "Modifier une tâche", description = "Tous les champs, statut compris (BLOCKED pour la bloquer).")
    public TaskResponse update(@PathVariable UUID id, @Valid @RequestBody TaskUpdateRequest request) {
        return service.update(id, request);
    }

    @PatchMapping("/tasks/{id}")
    @Operation(summary = "Mettre à jour l'avancement",
            description = "0 = TODO, 100 = DONE, entre les deux = IN_PROGRESS. 409 si la tâche est bloquée.")
    public TaskResponse updateProgress(@PathVariable UUID id, @Valid @RequestBody TaskProgressRequest request) {
        return service.updateProgress(id, request);
    }

    @DeleteMapping("/tasks/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une tâche")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
