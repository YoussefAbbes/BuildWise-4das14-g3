package com.dynamika.buildwise.search.controller;

import com.dynamika.buildwise.search.enums.SearchType;
import com.dynamika.buildwise.search.service.ISearchService;
import com.dynamika.buildwise.search.service.SearchReindexService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/search")
@Tag(name = "Search", description = "Recherche plein texte ; les index sont remplis par les événements")
public class SearchController {
    private static final Logger log = LoggerFactory.getLogger(SearchController.class);

    private final ISearchService service;
    private final SearchReindexService reindexService;
    private final int port;

    public SearchController(ISearchService service, SearchReindexService reindexService,
                            @Value("${server.port}") int port) {
        this.service = service;
        this.reindexService = reindexService;
        this.port = port;
    }

    // q absent : 400 par Spring ; q vide : 400 ici.
    @GetMapping
    @Operation(summary = "Rechercher dans un index ou dans tous les index autorisés",
            description = "Sans type, tous les index autorisés sont interrogés. Réponse : nom de l'index -> documents.")
    public Map<String, List<Map<String, Object>>> search(@RequestParam String q,
                                                         @RequestParam(required = false) @Parameter(schema = @Schema(allowableValues = {"projects", "workers", "materials", "alerts", "tasks", "budgets"})) String type,
                                                         @RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "20") int size) {
        log.info("requête reçue sur le port {}", port);   // pour voir la Gateway alterner entre deux instances
        if (q.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "le paramètre q est vide");
        }
        if (page < 0 || size < 1 || size > 100 || page > Integer.MAX_VALUE / size) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page doit être >= 0 et size entre 1 et 100");
        }
        return service.search(q, type == null ? null : type(type), page, size);
    }

    @PostMapping("/reindex")
    @Operation(summary = "Importer les données existantes des services BuildWise",
            description = "N'indexe que les données accessibles au compte authentifié.")
    public SearchReindexService.ReindexResult reindex() {
        return reindexService.reindex();
    }

    @GetMapping("/{type}/{id}")
    @Operation(summary = "Lire un document", description = "404 si le document n'existe pas, 400 si le type est inconnu.")
    public Object find(@PathVariable @Parameter(schema = @Schema(allowableValues = {"projects", "workers", "materials", "alerts", "tasks", "budgets"})) String type,
                       @PathVariable UUID id) {
        return service.find(type(type), id);
    }

    // Le type s'écrit comme le nom de l'index : "projects" -> PROJECTS. Inconnu : 400.
    private static SearchType type(String index) {
        return SearchType.fromIndex(index).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "type inconnu : " + index));
    }
}
