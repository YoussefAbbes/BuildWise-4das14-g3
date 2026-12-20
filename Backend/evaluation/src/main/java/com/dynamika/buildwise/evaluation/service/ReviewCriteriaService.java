package com.dynamika.buildwise.evaluation.service;

import com.dynamika.buildwise.evaluation.dto.ReviewCriteriaResponse;
import com.dynamika.buildwise.evaluation.dto.ReviewResponse;
import com.dynamika.buildwise.evaluation.model.ReviewCriteria;
import com.dynamika.buildwise.evaluation.repository.ReviewCriteriaRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

// Les cinq critères d'un avis. IReviewService (limité à l'entreprise de l'appelant) décide des avis visibles.
// Leur suppression suit celle de l'avis : voir ScopedReviewService.delete.
@Service
public class ReviewCriteriaService {

    private final ReviewCriteriaRepository criteria;
    private final IReviewService reviews;

    public ReviewCriteriaService(ReviewCriteriaRepository criteria, IReviewService reviews) {
        this.criteria = criteria;
        this.reviews = reviews;
    }

    /** Les critères des avis visibles par l'appelant ; un avis sans critères n'y est pas. */
    public List<ReviewCriteriaResponse> findAll() {
        List<UUID> visible = reviews.findAll(null).stream().map(ReviewResponse::id).toList();
        return criteria.findAllById(visible).stream().map(ReviewCriteriaService::toResponse).toList();
    }

    /** Crée ou remplace. NotFoundException si l'avis n'existe pas ou est celui d'une autre entreprise. */
    public ReviewCriteriaResponse save(UUID reviewId, List<Integer> marks) {
        reviews.findById(reviewId);
        return toResponse(criteria.save(new ReviewCriteria(reviewId, marks)));
    }

    private static ReviewCriteriaResponse toResponse(ReviewCriteria saved) {
        return new ReviewCriteriaResponse(saved.reviewId(), saved.marks());
    }
}
