package com.dynamika.buildwise.workforce.service;

import com.dynamika.buildwise.workforce.dto.WorkerRequest;
import com.dynamika.buildwise.workforce.dto.WorkerResponse;
import com.dynamika.buildwise.workforce.exception.NotFoundException;
import com.dynamika.buildwise.workforce.security.CompanyScope;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Décorateur de WorkerService : ajoute la limite à l'entreprise de l'appelant (voir security/CompanyScope).
 * L'ouvrier d'une autre entreprise répond 404, comme s'il n'existait pas.
 */
@Service
@Primary
public class ScopedWorkerService implements IWorkerService {
    private final WorkerService delegate;
    private final CompanyScope scope;

    public ScopedWorkerService(WorkerService delegate, CompanyScope scope) {
        this.delegate = delegate;
        this.scope = scope;
    }

    // ponytail: filtre en mémoire, tous les ouvriers sont lus ; findByCompanyId dans WorkerRepository
    // si leur nombre devient gênant.
    @Override
    public List<WorkerResponse> findAll() {
        UUID companyId = scope.companyId();
        return delegate.findAll().stream()
                .filter(worker -> companyId == null || companyId.equals(worker.companyId())).toList();
    }

    @Override
    public WorkerResponse findById(UUID id) {
        WorkerResponse worker = delegate.findById(id);
        if (!scope.allows(worker.companyId())) {
            throw new NotFoundException("ouvrier introuvable : " + id);
        }
        return worker;
    }

    @Override
    public WorkerResponse create(WorkerRequest request) {
        checkCompany(request);
        return delegate.create(request);
    }

    @Override
    public WorkerResponse update(UUID id, WorkerRequest request) {
        findById(id);
        checkCompany(request);
        return delegate.update(id, request);
    }

    @Override
    public void delete(UUID id) {
        findById(id);
        delegate.delete(id);
    }

    // Ni créer un ouvrier chez une autre entreprise, ni lui en donner un.
    private void checkCompany(WorkerRequest request) {
        if (!scope.allows(request.companyId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "companyId n'est pas votre entreprise");
        }
    }
}
