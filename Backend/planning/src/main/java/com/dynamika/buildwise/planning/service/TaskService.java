package com.dynamika.buildwise.planning.service;

import com.dynamika.buildwise.planning.dto.TaskProgressRequest;
import com.dynamika.buildwise.planning.dto.TaskRequest;
import com.dynamika.buildwise.planning.dto.TaskResponse;
import com.dynamika.buildwise.planning.dto.TaskUpdateRequest;
import com.dynamika.buildwise.planning.enums.ProjectStatus;
import com.dynamika.buildwise.planning.enums.TaskStatus;
import com.dynamika.buildwise.planning.events.ProjectProgressed;
import com.dynamika.buildwise.planning.events.ProjectUpserted;
import com.dynamika.buildwise.planning.events.TaskDelayed;
import com.dynamika.buildwise.planning.events.TaskDeleted;
import com.dynamika.buildwise.planning.events.TaskUpserted;
import com.dynamika.buildwise.planning.exception.ConflictException;
import com.dynamika.buildwise.planning.exception.NotFoundException;
import com.dynamika.buildwise.planning.mapper.PlanningMapper;
import com.dynamika.buildwise.planning.model.Phase;
import com.dynamika.buildwise.planning.model.Project;
import com.dynamika.buildwise.planning.model.Task;
import com.dynamika.buildwise.planning.repository.PhaseRepository;
import com.dynamika.buildwise.planning.repository.ProjectRepository;
import com.dynamika.buildwise.planning.repository.TaskRepository;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class TaskService implements ITaskService {
    private final TaskRepository tasks;
    private final PhaseRepository phases;
    private final ProjectRepository projects;
    private final PlanningMapper mapper;
    private final ApplicationEventPublisher events;

    public TaskService(TaskRepository tasks, PhaseRepository phases, ProjectRepository projects,
                       PlanningMapper mapper, ApplicationEventPublisher events) {
        this.tasks = tasks;
        this.phases = phases;
        this.projects = projects;
        this.mapper = mapper;
        this.events = events;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskResponse> findAll(UUID phaseId) {
        List<Task> found = phaseId == null ? tasks.findAll() : tasks.findByPhaseId(phaseId);
        return found.stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskResponse> findByProject(UUID projectId) {
        if (!projects.existsById(projectId)) {
            throw new NotFoundException("chantier introuvable : " + projectId);
        }
        return tasks.findByPhaseProjectIdOrderByPhasePositionAscPlannedEndAsc(projectId).stream()
                .map(mapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public TaskResponse findById(UUID id) {
        return mapper.toResponse(find(id));
    }

    @Override
    public TaskResponse create(TaskRequest request) {
        Phase phase = phases.findById(request.phaseId())
                .orElseThrow(() -> new NotFoundException("phase introuvable : " + request.phaseId()));
        Task task = mapper.toModel(request);
        phase.addTask(task);
        return mapper.toResponse(announce(tasks.save(task)));
    }

    @Override
    public TaskResponse update(UUID id, TaskUpdateRequest request) {
        return mapper.toResponse(announce(mapper.update(find(id), request)));
    }

    // Une tâche bloquée attend un matériau : on ne peut pas l'avancer. Le statut suit l'avancement.
    @Override
    public TaskResponse updateProgress(UUID id, TaskProgressRequest request) {
        Task task = find(id);
        if (task.getStatus() == TaskStatus.BLOCKED) {
            throw new ConflictException("tâche bloquée, avancement refusé : " + id);
        }
        int progress = request.progress();
        task.setProgress(progress);
        task.setStatus(progress == 0 ? TaskStatus.TODO : progress == 100 ? TaskStatus.DONE : TaskStatus.IN_PROGRESS);
        return mapper.toResponse(announce(task));
    }

    // orphanRemoval : retirée de la liste de sa phase, la tâche est supprimée.
    @Override
    public void delete(UUID id) {
        Task task = find(id);
        UUID projectId = task.getPhase().getProject().getId();
        task.getPhase().removeTask(task);
        events.publishEvent(new TaskDeleted(id));
        announceProgress(projectId);
    }

    // Annonce interne, envoyée à RabbitMQ par events/EventRelay.
    private Task announce(Task task) {
        events.publishEvent(upserted(task));
        announceDelay(task);
        announceProgress(task.getPhase().getProject().getId());
        return task;
    }

    private void announceDelay(Task task) {
        long daysLate = ChronoUnit.DAYS.between(task.getPlannedEnd(), LocalDate.now());
        ProjectStatus site = task.getPhase().getProject().getStatus();
        if (daysLate > 0 && task.getStatus() != TaskStatus.DONE
                && site != ProjectStatus.DONE && site != ProjectStatus.CANCELLED) {
            events.publishEvent(new TaskDelayed(task.getPhase().getProject().getId(), task.getId(), task.getName(), daysLate));
        }
    }

    private void announceProgress(UUID projectId) {
        events.publishEvent(new ProjectProgressed(projectId, (int) Math.round(tasks.averageProgress(projectId))));
    }

    /** Tout ce que les autres services doivent savoir sans attendre qu'on enregistre une tâche : voir events/Announcer. */
    @Transactional(readOnly = true)
    public void announceAll() {
        projects.findAll().forEach(project -> {
            events.publishEvent(new ProjectUpserted(project.getId(), project.getName(), project.getStatus(), project.getCompanyId()));
            announceProgress(project.getId());
        });
        tasks.findByPlannedEndBeforeAndStatusNot(LocalDate.now(), TaskStatus.DONE).forEach(this::announceDelay);
    }

    static TaskUpserted upserted(Task task) {
        Project project = task.getPhase().getProject();
        return new TaskUpserted(task.getId(), project.getId(), project.getName(), task.getName(), task.getStatus(),
                task.getRequiredSkill(), task.getPlannedEnd(), task.getProgress(), project.getCompanyId());
    }

    private Task find(UUID id) {
        return tasks.findById(id).orElseThrow(() -> new NotFoundException("tâche introuvable : " + id));
    }
}
