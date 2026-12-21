package com.dynamika.buildwise.workforce.service;

import com.dynamika.buildwise.workforce.dto.AssignmentRequest;
import com.dynamika.buildwise.workforce.dto.AssignmentResponse;
import com.dynamika.buildwise.workforce.dto.WorkerResponse;
import com.dynamika.buildwise.workforce.exception.NotFoundException;
import com.dynamika.buildwise.workforce.security.CompanyScope;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * Décorateur d'AssignmentService : une affectation appartient à l'entreprise de son ouvrier.
 * workers est le décorateur ScopedWorkerService : il ne rend que les ouvriers de l'appelant.
 */
@Service
@Primary
public class ScopedAssignmentService implements IAssignmentService {
    private final AssignmentService delegate;
    private final IWorkerService workers;
    private final IPlanningService planning;
    private final CompanyScope scope;

    public ScopedAssignmentService(AssignmentService delegate, IWorkerService workers, IPlanningService planning,
                                   CompanyScope scope) {
        this.delegate = delegate;
        this.workers = workers;
        this.planning = planning;
        this.scope = scope;
    }

    @Override
    public List<AssignmentResponse> findAll(UUID workerId) {
        List<AssignmentResponse> found = delegate.findAll(workerId);
        if (scope.companyId() == null) {
            return found;
        }
        Set<UUID> own = ownWorkers();
        return found.stream().filter(assignment -> own.contains(assignment.workerId())).toList();
    }

    @Override
    public AssignmentResponse findById(UUID id) {
        AssignmentResponse assignment = delegate.findById(id);
        if (scope.companyId() != null && !ownWorkers().contains(assignment.workerId())) {
            throw new NotFoundException("affectation introuvable : " + id);
        }
        return assignment;
    }

    // La tâche est vérifiée par le délégué : planning reçoit le même jeton et répond 404 pour celle d'une autre entreprise.
    @Override
    public AssignmentResponse create(AssignmentRequest request) {
        if (scope.companyId() != null) {
            workers.findById(request.workerId());
        }
        return delegate.create(request);
    }

    // À la modification le délégué ne vérifie pas la tâche : on la demande ici si elle change.
    @Override
    public AssignmentResponse update(UUID id, AssignmentRequest request) {
        AssignmentResponse before = findById(id);
        if (scope.companyId() != null) {
            workers.findById(request.workerId());
            if (!request.taskId().equals(before.taskId())) {
                planning.findTask(request.taskId());
            }
        }
        return delegate.update(id, request);
    }

    @Override
    public void delete(UUID id) {
        findById(id);
        delegate.delete(id);
    }

    private Set<UUID> ownWorkers() {
        return workers.findAll().stream().map(WorkerResponse::id).collect(Collectors.toSet());
    }
}
