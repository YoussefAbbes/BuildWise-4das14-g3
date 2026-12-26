package com.dynamika.buildwise.budget.service;

import com.dynamika.buildwise.budget.client.CompanyScope;
import com.dynamika.buildwise.budget.dto.CostEntryRequest;
import com.dynamika.buildwise.budget.dto.CostEntryResponse;
import com.dynamika.buildwise.budget.enums.CostSource;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

// Décorateur de CostEntryService : un appelant limité à son entreprise (CompanyScope) ne voit que ses chantiers.
// Un coût n'a pas de projectId : son chantier est celui de sa ligne, contrôlée par ScopedBudgetLineService.
@Service
@Primary
public class ScopedCostEntryService implements ICostEntryService {
    private final CostEntryService inner;
    private final IBudgetLineService lines;
    private final CompanyScope scope;

    public ScopedCostEntryService(CostEntryService inner, IBudgetLineService lines, CompanyScope scope) {
        this.inner = inner;
        this.lines = lines;
        this.scope = scope;
    }

    @Override
    public List<CostEntryResponse> findAll(UUID lineId) {
        checkLine(lineId);
        return inner.findAll(lineId);
    }

    @Override
    public CostEntryResponse findById(UUID lineId, UUID id) {
        checkLine(lineId);
        return inner.findById(lineId, id);
    }

    @Override
    public CostEntryResponse create(UUID lineId, CostEntryRequest request) {
        checkLine(lineId);
        return inner.create(lineId, request);
    }

    @Override
    public CostEntryResponse update(UUID lineId, UUID id, CostEntryRequest request) {
        checkLine(lineId);
        return inner.update(lineId, id, request);
    }

    @Override
    public void delete(UUID lineId, UUID id) {
        checkLine(lineId);
        inner.delete(lineId, id);
    }

    @Override
    public List<CostEntryResponse> findByProject(UUID projectId) {
        return scope.allows(projectId) ? inner.findByProject(projectId) : List.of();
    }

    // Appelé par BudgetEventListener, sans appelant : aucun filtre, le coût est toujours enregistré.
    @Override
    public boolean addFromEvent(UUID eventId, UUID projectId, CostSource source, BigDecimal amount, Instant occurredAt) {
        return inner.addFromEvent(eventId, projectId, source, amount, occurredAt);
    }

    private void checkLine(UUID lineId) {
        if (scope.restricted()) {
            lines.findById(lineId);
        }
    }
}
