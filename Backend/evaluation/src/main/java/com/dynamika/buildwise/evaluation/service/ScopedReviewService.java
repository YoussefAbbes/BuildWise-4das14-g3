package com.dynamika.buildwise.evaluation.service;

import com.dynamika.buildwise.evaluation.dto.ReviewRequest;
import com.dynamika.buildwise.evaluation.dto.ReviewResponse;
import com.dynamika.buildwise.evaluation.dto.ReviewUpdateRequest;
import com.dynamika.buildwise.evaluation.exception.NotFoundException;
import com.dynamika.buildwise.evaluation.repository.ReviewCriteriaRepository;
import com.dynamika.buildwise.evaluation.security.CompanyScope;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * Décorateur de ReviewService : un avis appartient à l'entreprise de son ouvrier (voir security/CompanyScope).
 * L'avis d'une autre entreprise répond 404, comme s'il n'existait pas.
 */
@Service
@Primary   // les contrôleurs demandent IReviewService : ils reçoivent celui-ci
public class ScopedReviewService implements IReviewService {
    private final ReviewService delegate;
    private final CompanyScope scope;
    private final ReviewCriteriaRepository criteria;
    private final SafetyWatch safety;

    public ScopedReviewService(ReviewService delegate, CompanyScope scope, ReviewCriteriaRepository criteria,
                               SafetyWatch safety) {
        this.delegate = delegate;
        this.scope = scope;
        this.criteria = criteria;
        this.safety = safety;
    }

    @Override
    public List<ReviewResponse> findAll(UUID workerId) {
        return scope.visible(delegate.findAll(workerId), ReviewResponse::workerId);
    }

    @Override
    public ReviewResponse findById(UUID id) {
        ReviewResponse review = delegate.findById(id);
        if (!scope.seesWorker(review.workerId())) {
            throw new NotFoundException("avis introuvable : " + id);
        }
        return review;
    }

    /** Pour modifier ou supprimer : workforce doit confirmer l'entreprise de l'ouvrier, la copie locale ne suffit pas. */
    @Override
    public ReviewResponse findForWrite(UUID id) {
        ReviewResponse review = delegate.findById(id);
        if (!scope.mayWriteOn(review.workerId())) {
            throw new NotFoundException("avis introuvable : " + id);
        }
        return review;
    }

    // Le délégué redemande l'ouvrier à workforce : deux appels, mais il reste utilisable sans la sécurité.
    @Override
    public ReviewResponse create(ReviewRequest request) {
        scope.requireWorker(request.workerId());
        return delegate.create(request);
    }

    @Override
    public ReviewResponse update(UUID id, ReviewUpdateRequest request) {
        findForWrite(id);
        return delegate.update(id, request);
    }

    // L'avis d'abord : si la suite échoue, il reste des critères sans avis, que GET /reviews/criteria ne montre pas.
    @Override
    public void delete(UUID id) {
        ReviewResponse review = findForWrite(id);
        delegate.delete(id);
        criteria.deleteById(id);
        safety.recheck(review.workerId());
    }
}
