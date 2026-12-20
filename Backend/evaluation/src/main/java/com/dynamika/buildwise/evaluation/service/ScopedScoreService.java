package com.dynamika.buildwise.evaluation.service;

import com.dynamika.buildwise.evaluation.dto.WorkerScoreResponse;
import com.dynamika.buildwise.evaluation.exception.NotFoundException;
import com.dynamika.buildwise.evaluation.security.CompanyScope;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * Décorateur de ScoreService : une note appartient à l'entreprise de son ouvrier (voir security/CompanyScope).
 * Seules les lectures sont limitées ; refresh et rename sont des recalculs internes.
 */
@Service
@Primary
public class ScopedScoreService implements IScoreService {
    private final ScoreService delegate;
    private final CompanyScope scope;

    public ScopedScoreService(ScoreService delegate, CompanyScope scope) {
        this.delegate = delegate;
        this.scope = scope;
    }

    // ponytail: un appel à workforce par ouvrier noté, comme dans ScopedReviewService.
    @Override
    public List<WorkerScoreResponse> findAll() {
        return delegate.findAll().stream().filter(score -> scope.seesWorker(score.workerId())).toList();
    }

    // Un ouvrier de l'entreprise sans avis garde 0 / 0 ; 404 seulement pour l'ouvrier d'une autre entreprise ou inconnu.
    @Override
    public WorkerScoreResponse findByWorkerId(UUID workerId) {
        if (!scope.seesWorker(workerId)) {
            throw new NotFoundException("ouvrier introuvable : " + workerId);
        }
        return delegate.findByWorkerId(workerId);
    }

    @Override
    public void refresh(UUID workerId, String fullName) {
        delegate.refresh(workerId, fullName);
    }

    @Override
    public void rename(UUID workerId, String fullName) {
        delegate.rename(workerId, fullName);
    }
}
