package com.dynamika.buildwise.evaluation.service;

import com.dynamika.buildwise.evaluation.dto.ReviewRequest;
import com.dynamika.buildwise.evaluation.dto.ReviewResponse;
import com.dynamika.buildwise.evaluation.dto.ReviewUpdateRequest;
import com.dynamika.buildwise.evaluation.exception.NotFoundException;
import com.dynamika.buildwise.evaluation.repository.ReviewCriteriaRepository;
import com.dynamika.buildwise.evaluation.security.CompanyScope;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

    public ScopedReviewService(ReviewService delegate, CompanyScope scope, ReviewCriteriaRepository criteria) {
        this.delegate = delegate;
        this.scope = scope;
        this.criteria = criteria;
    }

    // ponytail: un appel à workforce par ouvrier différent ; un seul GET /workers dans WorkforceClient
    // si leur nombre devient gênant.
    @Override
    public List<ReviewResponse> findAll(UUID workerId) {
        Map<UUID, Boolean> seen = new HashMap<>();
        return delegate.findAll(workerId).stream()
                .filter(review -> seen.computeIfAbsent(review.workerId(), scope::seesWorker)).toList();
    }

    @Override
    public ReviewResponse findById(UUID id) {
        ReviewResponse review = delegate.findById(id);
        if (!scope.seesWorker(review.workerId())) {
            throw new NotFoundException("avis introuvable : " + id);
        }
        return review;
    }

    // Rien à ajouter : le délégué demande déjà l'ouvrier à workforce, qui répond 404 pour une autre entreprise.
    @Override
    public ReviewResponse create(ReviewRequest request) {
        return delegate.create(request);
    }

    @Override
    public ReviewResponse update(UUID id, ReviewUpdateRequest request) {
        findById(id);
        return delegate.update(id, request);
    }

    // L'avis d'abord : si la suite échoue, il reste des critères sans avis, que GET /reviews/criteria ne montre pas.
    @Override
    public void delete(UUID id) {
        findById(id);
        delegate.delete(id);
        criteria.deleteById(id);
    }
}
