package com.dynamika.buildwise.planning.controller;

import com.dynamika.buildwise.planning.dto.ProjectProgress;
import com.dynamika.buildwise.planning.dto.ProjectRequest;
import com.dynamika.buildwise.planning.dto.ProjectResponse;
import com.dynamika.buildwise.planning.service.IProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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

// /projects/*/budget, /projects/*/costs et /projects/*/material-stock n'arrivent pas ici :
// la Gateway les envoie à budget et à materials.
@RestController
@RequestMapping("/projects")
@Tag(name = "Projects", description = "Les chantiers et leur avancement")
public class ProjectController {
    private static final Logger log = LoggerFactory.getLogger(ProjectController.class);

    private final IProjectService service;
    private final int port;

    public ProjectController(IProjectService service, @Value("${server.port}") int port) {
        this.service = service;
        this.port = port;
    }

    @GetMapping
    @Operation(summary = "Lister les chantiers", description = "Avec companyId : ceux d'une seule entreprise.")
    public List<ProjectResponse> findAll(@RequestParam(required = false) UUID companyId) {
        log.info("requête reçue sur le port {}", port);   // pour voir la Gateway alterner entre deux instances
        return service.findAll(companyId);
    }

    // Appelé par materials (le chantier existe-t-il ?) : route et réponse ne changent pas.
    @GetMapping("/{id}")
    @Operation(summary = "Lire un chantier", description = "404 si le chantier n'existe pas.")
    public ProjectResponse findById(@PathVariable UUID id) {
        log.info("requête reçue sur le port {}", port);
        return service.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un chantier", description = "Ses phases et ses tâches se créent ensuite.")
    public ProjectResponse create(@Valid @RequestBody ProjectRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un chantier")
    public ProjectResponse update(@PathVariable UUID id, @Valid @RequestBody ProjectRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un chantier", description = "Supprime aussi ses phases et ses tâches.")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }

    // Appelé par budget pour sa projection : route et réponse ne changent pas.
    @GetMapping("/{id}/progress")
    @Operation(summary = "Avancement global d'un chantier",
            description = "Moyenne de l'avancement de ses tâches, nombre de tâches et de tâches finies.")
    public ProjectProgress progress(@PathVariable UUID id) {
        return service.progress(id);
    }
}
