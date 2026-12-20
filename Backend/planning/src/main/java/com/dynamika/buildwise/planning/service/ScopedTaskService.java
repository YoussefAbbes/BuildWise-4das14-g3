package com.dynamika.buildwise.planning.service;

import com.dynamika.buildwise.planning.dto.ProjectResponse;
import com.dynamika.buildwise.planning.dto.TaskOriginResponse;
import com.dynamika.buildwise.planning.dto.TaskProgressRequest;
import com.dynamika.buildwise.planning.dto.TaskRequest;
import com.dynamika.buildwise.planning.dto.TaskResponse;
import com.dynamika.buildwise.planning.dto.TaskUpdateRequest;
import com.dynamika.buildwise.planning.exception.NotFoundException;
import com.dynamika.buildwise.planning.repository.PhaseRepository;
import com.dynamika.buildwise.planning.security.CompanyScope;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Décorateur de TaskService : une tâche appartient à l'entreprise de son chantier.
 * projects est le décorateur ScopedProjectService : il ne rend que les chantiers de l'appelant.
 */
@Service
@Primary
public class ScopedTaskService implements ITaskService {
    private final TaskService delegate;
    private final IProjectService projects;
    private final PhaseRepository phases;
    private final CompanyScope scope;
    private final TaskOriginService origins;

    public ScopedTaskService(TaskService delegate, IProjectService projects, PhaseRepository phases, CompanyScope scope,
                             TaskOriginService origins) {
        this.delegate = delegate;
        this.projects = projects;
        this.phases = phases;
        this.scope = scope;
        this.origins = origins;
    }

    // ponytail: filtre en mémoire, toutes les tâches sont lues ; une requête par entreprise dans TaskRepository
    // si leur nombre devient gênant.
    @Override
    public List<TaskResponse> findAll(UUID phaseId) {
        List<TaskResponse> found = delegate.findAll(phaseId);
        if (scope.companyId() == null) {
            return found;
        }
        Set<UUID> own = ownProjects();
        return found.stream().filter(task -> own.contains(task.projectId())).toList();
    }

    @Override
    public List<TaskResponse> findByProject(UUID projectId) {
        projects.findById(projectId);
        return delegate.findByProject(projectId);
    }

    @Override
    public TaskResponse findById(UUID id) {
        TaskResponse task = delegate.findById(id);
        if (scope.companyId() != null && !ownProjects().contains(task.projectId())) {
            throw new NotFoundException("tâche introuvable : " + id);
        }
        return task;
    }

    /** 404 aussi pour la tâche d'une autre entreprise. */
    public TaskOriginResponse findOrigin(UUID id) {
        findById(id);
        return origins.find(id);
    }

    // Même 404 pour une phase inconnue et pour celle d'une autre entreprise.
    // Une seule transaction : pas de tâche sans son origine.
    @Override
    @Transactional
    public TaskResponse create(TaskRequest request) {
        if (scope.companyId() != null) {
            phases.findById(request.phaseId())
                    .filter(phase -> ownProjects().contains(phase.getProject().getId()))
                    .orElseThrow(() -> new NotFoundException("phase introuvable : " + request.phaseId()));
        }
        TaskResponse created = delegate.create(request);
        origins.record(created.id());
        return created;
    }

    @Override
    public TaskResponse update(UUID id, TaskUpdateRequest request) {
        findById(id);
        return delegate.update(id, request);
    }

    @Override
    public TaskResponse updateProgress(UUID id, TaskProgressRequest request) {
        findById(id);
        return delegate.updateProgress(id, request);
    }

    @Override
    public void delete(UUID id) {
        findById(id);
        origins.checkDeletable(id);
        delegate.delete(id);
    }

    private Set<UUID> ownProjects() {
        return projects.findAll(null).stream().map(ProjectResponse::id).collect(Collectors.toSet());
    }
}
