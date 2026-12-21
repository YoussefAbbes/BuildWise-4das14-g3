package com.dynamika.buildwise.workforce.service;

import com.dynamika.buildwise.workforce.dto.TimesheetRequest;
import com.dynamika.buildwise.workforce.dto.TimesheetResponse;
import com.dynamika.buildwise.workforce.dto.WorkerResponse;
import com.dynamika.buildwise.workforce.exception.NotFoundException;
import com.dynamika.buildwise.workforce.exception.UpstreamException;
import com.dynamika.buildwise.workforce.security.CompanyScope;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * Décorateur de TimesheetService : un pointage appartient à l'entreprise de son ouvrier.
 * workers est le décorateur ScopedWorkerService : il ne rend que les ouvriers de l'appelant.
 */
@Service
@Primary
public class ScopedTimesheetService implements ITimesheetService {
    private static final Logger log = LoggerFactory.getLogger(ScopedTimesheetService.class);

    private final TimesheetService delegate;
    private final IWorkerService workers;
    private final IPlanningService planning;
    private final CompanyScope scope;

    public ScopedTimesheetService(TimesheetService delegate, IWorkerService workers, IPlanningService planning,
                                  CompanyScope scope) {
        this.delegate = delegate;
        this.workers = workers;
        this.planning = planning;
        this.scope = scope;
    }

    @Override
    public List<TimesheetResponse> findAll(UUID workerId) {
        List<TimesheetResponse> found = delegate.findAll(workerId);
        if (scope.companyId() == null) {
            return found;
        }
        Set<UUID> own = ownWorkers();
        return found.stream().filter(timesheet -> own.contains(timesheet.workerId())).toList();
    }

    @Override
    public TimesheetResponse findById(UUID id) {
        TimesheetResponse timesheet = delegate.findById(id);
        if (scope.companyId() != null && !ownWorkers().contains(timesheet.workerId())) {
            throw new NotFoundException("pointage introuvable : " + id);
        }
        return timesheet;
    }

    @Override
    public TimesheetResponse create(TimesheetRequest request) {
        if (scope.companyId() != null) {
            workers.findById(request.workerId());
            checkTask(request.taskId());
        }
        return delegate.create(request);
    }

    @Override
    public TimesheetResponse update(UUID id, TimesheetRequest request) {
        TimesheetResponse before = findById(id);
        if (scope.companyId() != null) {
            workers.findById(request.workerId());
            if (!request.taskId().equals(before.taskId())) {
                checkTask(request.taskId());
            }
        }
        return delegate.update(id, request);
    }

    @Override
    public void delete(UUID id) {
        findById(id);
        delegate.delete(id);
    }

    // planning reçoit le même jeton : 404 pour la tâche d'une autre entreprise, et ce 404 remonte.
    // planning en panne : le pointage passe quand même, comme dans TimesheetService.
    private void checkTask(UUID taskId) {
        try {
            planning.findTask(taskId);
        } catch (UpstreamException e) {
            log.warn("entreprise de la tâche {} non vérifiée : {}", taskId, e.toString());
        }
    }

    private Set<UUID> ownWorkers() {
        return workers.findAll().stream().map(WorkerResponse::id).collect(Collectors.toSet());
    }
}
