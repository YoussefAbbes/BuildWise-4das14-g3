package com.dynamika.buildwise.evaluation.controller;

import com.dynamika.buildwise.evaluation.dto.ReviewCriteriaRequest;
import com.dynamika.buildwise.evaluation.dto.ReviewCriteriaResponse;
import com.dynamika.buildwise.evaluation.service.ReviewCriteriaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// À côté de ReviewController, qui ne change pas. "/reviews/criteria" passe avant son "/reviews/{id}" :
// Spring choisit toujours le chemin sans variable.
@RestController
@RequestMapping("/reviews")
@Tag(name = "Review criteria", description = "Les cinq critères d'un avis")
public class ReviewCriteriaController {

    private final ReviewCriteriaService service;

    public ReviewCriteriaController(ReviewCriteriaService service) {
        this.service = service;
    }

    @GetMapping("/criteria")
    @Operation(summary = "Lister les critères des avis", description = "Les mêmes avis que GET /reviews.")
    public List<ReviewCriteriaResponse> findAll() {
        return service.findAll();
    }

    @PutMapping("/{id}/criteria")
    @Operation(summary = "Enregistrer les critères d'un avis",
            description = "Crée ou remplace. 404 si l'avis n'existe pas. La note de l'avis ne change pas.")
    public ReviewCriteriaResponse save(@PathVariable UUID id, @Valid @RequestBody ReviewCriteriaRequest request) {
        // FiveMarks a déjà vérifié que ce sont des entiers
        return service.save(id, request.marks().stream().map(Integer.class::cast).toList());
    }
}
