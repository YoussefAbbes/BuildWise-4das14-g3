package com.dynamika.buildwise.budget.service;

import com.dynamika.buildwise.budget.client.CompanyScope;
import com.dynamika.buildwise.budget.dto.BudgetLineRequest;
import com.dynamika.buildwise.budget.dto.BudgetLineResponse;
import com.dynamika.buildwise.budget.dto.ProjectBudget;
import com.dynamika.buildwise.budget.exception.NotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

// Décorateur de BudgetLineService : un appelant limité à son entreprise (CompanyScope) ne voit que ses chantiers.
@Service
@Primary
public class ScopedBudgetLineService implements IBudgetLineService {
    private final BudgetLineService inner;
    private final CompanyScope scope;

    public ScopedBudgetLineService(BudgetLineService inner, CompanyScope scope) {
        this.inner = inner;
        this.scope = scope;
    }

    @Override
    public List<BudgetLineResponse> findAll(UUID projectId) {
        return inner.findAll(projectId).stream().filter(line -> scope.allows(line.projectId())).toList();
    }

    @Override
    public BudgetLineResponse findById(UUID id) {
        BudgetLineResponse line = inner.findById(id);
        if (!scope.allows(line.projectId())) {
            throw new NotFoundException("ligne de budget introuvable : " + id);
        }
        return line;
    }

    @Override
    public BudgetLineResponse create(BudgetLineRequest request) {
        scope.check(request.projectId());
        return inner.create(request);
    }

    // La ligne actuelle, puis le chantier demandé : une ligne ne passe pas chez une autre entreprise.
    @Override
    public BudgetLineResponse update(UUID id, BudgetLineRequest request) {
        checkMine(id);
        scope.check(request.projectId());
        return inner.update(id, request);
    }

    @Override
    public void delete(UUID id) {
        checkMine(id);
        inner.delete(id);
    }

    @Override
    public ProjectBudget budget(UUID projectId) {
        scope.check(projectId);
        return inner.budget(projectId);
    }

    // Appelé par BudgetEventListener, sans appelant : aucun filtre.
    @Override
    public void checkOverrun(UUID projectId) {
        inner.checkOverrun(projectId);
    }

    private void checkMine(UUID id) {
        if (scope.restricted()) {
            findById(id);
        }
    }
}
