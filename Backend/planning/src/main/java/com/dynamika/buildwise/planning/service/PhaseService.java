package com.dynamika.buildwise.planning.service;

import com.dynamika.buildwise.planning.dto.PhaseRequest;
import com.dynamika.buildwise.planning.dto.PhaseResponse;
import com.dynamika.buildwise.planning.events.TaskDeleted;
import com.dynamika.buildwise.planning.exception.NotFoundException;
import com.dynamika.buildwise.planning.mapper.PlanningMapper;
import com.dynamika.buildwise.planning.model.Phase;
import com.dynamika.buildwise.planning.model.Project;
import com.dynamika.buildwise.planning.model.Task;
import com.dynamika.buildwise.planning.repository.PhaseRepository;
import com.dynamika.buildwise.planning.repository.ProjectRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PhaseService implements IPhaseService {
    private final PhaseRepository phases;
    private final ProjectRepository projects;
    private final PlanningMapper mapper;
    private final ApplicationEventPublisher events;

    public PhaseService(PhaseRepository phases, ProjectRepository projects, PlanningMapper mapper,
                        ApplicationEventPublisher events) {
        this.phases = phases;
        this.projects = projects;
        this.mapper = mapper;
        this.events = events;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PhaseResponse> findAll(UUID projectId) {
        findProject(projectId);
        return phases.findByProjectIdOrderByPosition(projectId).stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PhaseResponse findById(UUID projectId, UUID id) {
        return mapper.toResponse(find(projectId, id));
    }

    @Override
    public PhaseResponse create(UUID projectId, PhaseRequest request) {
        Project project = findProject(projectId);
        Phase phase = mapper.toModel(request);
        project.addPhase(phase);
        return mapper.toResponse(phases.save(phase));
    }

    @Override
    public PhaseResponse update(UUID projectId, UUID id, PhaseRequest request) {
        return mapper.toResponse(mapper.update(find(projectId, id), request));
    }

    // orphanRemoval : retirée de la liste de son chantier, la phase est supprimée avec ses tâches.
    @Override
    public void delete(UUID projectId, UUID id) {
        Phase phase = find(projectId, id);
        List<UUID> tasks = phase.getTasks().stream().map(Task::getId).toList();
        phase.getProject().removePhase(phase);
        tasks.forEach(task -> events.publishEvent(new TaskDeleted(task)));
    }

    private Project findProject(UUID projectId) {
        return projects.findById(projectId)
                .orElseThrow(() -> new NotFoundException("chantier introuvable : " + projectId));
    }

    private Phase find(UUID projectId, UUID id) {
        findProject(projectId);
        return phases.findByIdAndProjectId(id, projectId)
                .orElseThrow(() -> new NotFoundException("phase introuvable dans ce chantier : " + id));
    }
}
