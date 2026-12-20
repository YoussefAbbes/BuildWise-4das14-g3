package com.dynamika.buildwise.planning.service;

import com.dynamika.buildwise.planning.dto.ProjectProgress;
import com.dynamika.buildwise.planning.dto.ProjectRequest;
import com.dynamika.buildwise.planning.dto.ProjectResponse;
import com.dynamika.buildwise.planning.exception.NotFoundException;
import com.dynamika.buildwise.planning.security.CompanyScope;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * Décorateur de ProjectService : ajoute la limite à l'entreprise de l'appelant (voir security/CompanyScope).
 * Le chantier d'une autre entreprise répond 404, comme s'il n'existait pas.
 */
@Service
@Primary   // les contrôleurs demandent IProjectService : ils reçoivent celui-ci
public class ScopedProjectService implements IProjectService {
    private final ProjectService delegate;
    private final CompanyScope scope;

    public ScopedProjectService(ProjectService delegate, CompanyScope scope) {
        this.delegate = delegate;
        this.scope = scope;
    }

    // L'entreprise du jeton passe avant celle du paramètre.
    @Override
    public List<ProjectResponse> findAll(UUID companyId) {
        UUID own = scope.companyId();
        return delegate.findAll(own != null ? own : companyId);
    }

    @Override
    public ProjectResponse findById(UUID id) {
        ProjectResponse project = delegate.findById(id);
        if (!scope.allows(project.companyId())) {
            throw new NotFoundException("chantier introuvable : " + id);
        }
        return project;
    }

    @Override
    public ProjectResponse create(ProjectRequest request) {
        checkCompany(request);
        return delegate.create(request);
    }

    @Override
    public ProjectResponse update(UUID id, ProjectRequest request) {
        findById(id);
        checkCompany(request);
        return delegate.update(id, request);
    }

    @Override
    public void delete(UUID id) {
        findById(id);
        delegate.delete(id);
    }

    @Override
    public ProjectProgress progress(UUID id) {
        findById(id);
        return delegate.progress(id);
    }

    // Ni créer un chantier chez une autre entreprise, ni lui en donner un.
    private void checkCompany(ProjectRequest request) {
        if (!scope.allows(request.companyId())) {
            throw new NotFoundException("entreprise introuvable : " + request.companyId());
        }
    }
}
