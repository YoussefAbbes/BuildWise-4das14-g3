package com.dynamika.buildwise.workforce.service;

import com.dynamika.buildwise.workforce.dto.TimesheetRequest;
import com.dynamika.buildwise.workforce.dto.TimesheetResponse;
import com.dynamika.buildwise.workforce.dto.TaskDto;
import com.dynamika.buildwise.workforce.events.HoursLogged;
import com.dynamika.buildwise.workforce.exception.NotFoundException;
import com.dynamika.buildwise.workforce.mapper.WorkforceMapper;
import com.dynamika.buildwise.workforce.model.Timesheet;
import com.dynamika.buildwise.workforce.model.Worker;
import com.dynamika.buildwise.workforce.repository.TimesheetRepository;
import com.dynamika.buildwise.workforce.repository.WorkerRepository;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

@Service
public class TimesheetService implements ITimesheetService {
    private static final Logger log = LoggerFactory.getLogger(TimesheetService.class);

    private final TimesheetRepository timesheets;
    private final WorkerRepository workers;
    private final WorkforceMapper mapper;
    private final IPlanningService planning;
    private final ApplicationEventPublisher events;

    public TimesheetService(TimesheetRepository timesheets, WorkerRepository workers, WorkforceMapper mapper,
                            IPlanningService planning, ApplicationEventPublisher events) {
        this.timesheets = timesheets;
        this.workers = workers;
        this.mapper = mapper;
        this.planning = planning;
        this.events = events;
    }

    @Override
    public List<TimesheetResponse> findAll(UUID workerId) {
        List<Timesheet> found = workerId == null ? timesheets.findAll() : timesheets.findByWorkerId(workerId);
        return found.stream().map(mapper::toResponse).toList();
    }

    @Override
    public TimesheetResponse findById(UUID id) {
        return timesheets.findById(id).map(mapper::toResponse)
                .orElseThrow(() -> new NotFoundException("pointage introuvable : " + id));
    }

    @Override
    public TimesheetResponse create(TimesheetRequest request) {
        Worker worker = findWorker(request.workerId());
        Timesheet saved = timesheets.save(mapper.toModel(request));
        events.publishEvent(new HoursLogged(projectOf(saved.taskId()), saved.taskId(), saved.workerId(),
                saved.hours(), worker.hourlyRate(), saved.date()));
        return mapper.toResponse(saved);
    }

    @Override
    public TimesheetResponse update(UUID id, TimesheetRequest request) {
        findById(id);
        checkWorker(request.workerId());
        return mapper.toResponse(timesheets.save(mapper.toModel(id, request)));
    }

    @Override
    public void delete(UUID id) {
        findById(id);
        timesheets.deleteById(id);
    }

    private Worker findWorker(UUID workerId) {
        return workers.findById(workerId)
                .orElseThrow(() -> new NotFoundException("ouvrier introuvable : " + workerId));
    }

    private void checkWorker(UUID workerId) {
        findWorker(workerId);
    }

    private UUID projectOf(UUID taskId) {
        try {
            return planning.findTask(taskId).map(TaskDto::projectId).orElse(null);
        } catch (RuntimeException e) {
            log.warn("Impossible de récupérer le chantier de la tâche {} pour l'événement HoursLogged", taskId, e);
            return null;
        }
    }
}
