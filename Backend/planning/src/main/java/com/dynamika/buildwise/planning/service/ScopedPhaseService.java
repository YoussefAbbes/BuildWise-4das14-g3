package com.dynamika.buildwise.planning.service;

import com.dynamika.buildwise.planning.dto.PhaseRequest;
import com.dynamika.buildwise.planning.dto.PhaseResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * Décorateur de PhaseService : une phase appartient à l'entreprise de son chantier.
 * projects est le décorateur ScopedProjectService : son findById répond 404 pour le chantier d'une autre entreprise.
 */
@Service
@Primary
public class ScopedPhaseService implements IPhaseService {
    private final PhaseService delegate;
    private final IProjectService projects;

    public ScopedPhaseService(PhaseService delegate, IProjectService projects) {
        this.delegate = delegate;
        this.projects = projects;
    }

    @Override
    public List<PhaseResponse> findAll(UUID projectId) {
        projects.findById(projectId);
        return delegate.findAll(projectId);
    }

    @Override
    public PhaseResponse findById(UUID projectId, UUID id) {
        projects.findById(projectId);
        return delegate.findById(projectId, id);
    }

    @Override
    public PhaseResponse create(UUID projectId, PhaseRequest request) {
        projects.findById(projectId);
        return delegate.create(projectId, request);
    }

    @Override
    public PhaseResponse update(UUID projectId, UUID id, PhaseRequest request) {
        projects.findById(projectId);
        return delegate.update(projectId, id, request);
    }

    @Override
    public void delete(UUID projectId, UUID id) {
        projects.findById(projectId);
        delegate.delete(projectId, id);
    }
}
