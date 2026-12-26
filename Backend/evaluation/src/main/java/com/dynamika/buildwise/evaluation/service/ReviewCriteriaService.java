package com.dynamika.buildwise.evaluation.service;

import com.dynamika.buildwise.evaluation.dto.ReviewCriteriaResponse;
import com.dynamika.buildwise.evaluation.dto.ReviewResponse;
import com.dynamika.buildwise.evaluation.events.ReviewCriteriaSaved;
import com.dynamika.buildwise.evaluation.events.SafetyAlert;
import com.dynamika.buildwise.evaluation.model.KnownWorker;
import com.dynamika.buildwise.evaluation.model.ReviewCriteria;
import com.dynamika.buildwise.evaluation.repository.ReviewCriteriaRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

// Les cinq critères d'un avis. IReviewService (limité à l'entreprise de l'appelant) décide des avis visibles.
// Leur suppression suit celle de l'avis : voir ScopedReviewService.delete.
@Service
public class ReviewCriteriaService {

    private static final int SAFETY = 2;   // la place de la sécurité dans les cinq notes (voir ReviewCriteria)
    private static final int LOW = 2;

    private final ReviewCriteriaRepository criteria;
    private final IReviewService reviews;
    private final KnownWorkerService known;
    private final ApplicationEventPublisher events;

    public ReviewCriteriaService(ReviewCriteriaRepository criteria, IReviewService reviews,
                                 KnownWorkerService known, ApplicationEventPublisher events) {
        this.criteria = criteria;
        this.reviews = reviews;
        this.known = known;
        this.events = events;
    }

    /** Les critères des avis visibles par l'appelant ; un avis sans critères n'y est pas. */
    public List<ReviewCriteriaResponse> findAll() {
        List<UUID> visible = reviews.findAll(null).stream().map(ReviewResponse::id).toList();
        return criteria.findAllById(visible).stream().map(ReviewCriteriaService::toResponse).toList();
    }

    /** Crée ou remplace. NotFoundException si l'avis n'existe pas ou est celui d'une autre entreprise. */
    public ReviewCriteriaResponse save(UUID reviewId, List<Integer> marks) {
        ReviewResponse review = reviews.findForWrite(reviewId);
        boolean alreadyLow = criteria.findById(reviewId).filter(before -> isLow(before.marks())).isPresent();
        ReviewCriteria saved = criteria.save(new ReviewCriteria(reviewId, marks));
        events.publishEvent(new ReviewCriteriaSaved(reviewId, review.workerId()));
        if (isLow(marks) && !alreadyLow) {   // corriger un avis déjà signalé ne relance pas l'alerte
            KnownWorker worker = known.find(review.workerId()).orElse(new KnownWorker(review.workerId(), null, null));
            events.publishEvent(new SafetyAlert(reviewId, worker.workerId(), worker.fullName(), worker.companyId(),
                    review.projectId(), marks.get(SAFETY)));
        }
        return toResponse(saved);
    }

    private static boolean isLow(List<Integer> marks) {
        return marks.get(SAFETY) <= LOW;
    }

    private static ReviewCriteriaResponse toResponse(ReviewCriteria saved) {
        return new ReviewCriteriaResponse(saved.reviewId(), saved.marks());
    }
}
