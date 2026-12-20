package com.dynamika.buildwise.planning.controller;

import com.dynamika.buildwise.planning.dto.TaskOriginResponse;
import com.dynamika.buildwise.planning.service.ScopedTaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Tasks")
public class TaskOriginController {
    private final ScopedTaskService service;

    public TaskOriginController(ScopedTaskService service) {
        this.service = service;
    }

    // Lu par le front : le bouton Supprimer du chef de chantier reste visible 15 minutes. Route et réponse ne changent pas.
    @GetMapping("/tasks/{id}/origin")
    @Operation(summary = "Qui a créé une tâche, et quand",
            description = "404 si la tâche n'existe pas ou si son auteur n'a pas été noté.")
    public TaskOriginResponse findOrigin(@PathVariable UUID id) {
        return service.findOrigin(id);
    }
}
