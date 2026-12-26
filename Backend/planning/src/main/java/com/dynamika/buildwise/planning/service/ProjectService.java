package com.dynamika.buildwise.planning.service;

import com.dynamika.buildwise.planning.dto.ProjectProgress;
import com.dynamika.buildwise.planning.dto.ProjectRequest;
import com.dynamika.buildwise.planning.dto.ProjectResponse;
import com.dynamika.buildwise.planning.enums.ProjectStatus;
import com.dynamika.buildwise.planning.enums.TaskStatus;
import com.dynamika.buildwise.planning.events.ProjectDeleted;
import com.dynamika.buildwise.planning.events.ProjectUpserted;
import com.dynamika.buildwise.planning.events.TaskDeleted;
import com.dynamika.buildwise.planning.exception.ConflictException;
import com.dynamika.buildwise.planning.exception.NotFoundException;
import com.dynamika.buildwise.planning.mapper.PlanningMapper;
import com.dynamika.buildwise.planning.model.Project;
import com.dynamika.buildwise.planning.model.Task;
import com.dynamika.buildwise.planning.repository.ProjectRepository;
import com.dynamika.buildwise.planning.repository.TaskRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ProjectService implements IProjectService {
    private final ProjectRepository projects;
    private final TaskRepository tasks;
    private final PlanningMapper mapper;
    private final ApplicationEventPublisher events;

    public ProjectService(ProjectRepository projects, TaskRepository tasks, PlanningMapper mapper,
                          ApplicationEventPublisher events) {
        this.projects = projects;
        this.tasks = tasks;
        this.mapper = mapper;
        this.events = events;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectResponse> findAll(UUID companyId) {
        List<Project> found = companyId == null ? projects.findAll() : projects.findByCompanyId(companyId);
        return found.stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectResponse findById(UUID id) {
        return mapper.toResponse(find(id));
    }

    // Hibernate génère l'UUID au save.
    @Override
    public ProjectResponse create(ProjectRequest request) {
        return mapper.toResponse(announce(projects.save(mapper.toModel(request))));
    }

    // L'entité chargée est suivie par Hibernate : les changements sont écrits au commit, sans save.
    @Override
    public ProjectResponse update(UUID id, ProjectRequest request) {
        Project project = find(id);
        String before = project.getName();
        if (request.status() == ProjectStatus.DONE && project.getStatus() != ProjectStatus.DONE) {
            long left = tasks.countByPhaseProjectId(id) - tasks.countByPhaseProjectIdAndStatus(id, TaskStatus.DONE);
            if (left > 0) {
                throw new ConflictException("il reste " + left + (left > 1 ? " tâches" : " tâche")
                        + " à finir ou à supprimer avant de terminer ce chantier");
            }
        }
        ProjectResponse saved = mapper.toResponse(announce(mapper.update(project, request)));
        if (!before.equals(project.getName())) {   // search garde le nom du chantier avec chaque tâche
            project.getPhases().forEach(phase -> phase.getTasks()
                    .forEach(task -> events.publishEvent(TaskService.upserted(task))));
        }
        return saved;
    }

    // cascade = ALL + orphanRemoval : les phases partent avec le chantier, et les tâches avec les phases.
    @Override
    public void delete(UUID id) {
        Project project = find(id);
        List<UUID> gone = project.getPhases().stream().flatMap(p -> p.getTasks().stream()).map(Task::getId).toList();
        projects.delete(project);
        gone.forEach(task -> events.publishEvent(new TaskDeleted(task)));
        events.publishEvent(new ProjectDeleted(id));
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectProgress progress(UUID id) {
        find(id);
        return new ProjectProgress(id, (int) Math.round(tasks.averageProgress(id)),
                tasks.countByPhaseProjectId(id), tasks.countByPhaseProjectIdAndStatus(id, TaskStatus.DONE));
    }

    // Annonce interne ; events/EventRelay l'envoie à RabbitMQ après le commit, s'il est activé (sinon rien).
    private Project announce(Project project) {
        events.publishEvent(new ProjectUpserted(project.getId(), project.getName(), project.getStatus(),
                project.getCompanyId()));
        return project;
    }

    private Project find(UUID id) {
        return projects.findById(id).orElseThrow(() -> new NotFoundException("chantier introuvable : " + id));
    }
}
