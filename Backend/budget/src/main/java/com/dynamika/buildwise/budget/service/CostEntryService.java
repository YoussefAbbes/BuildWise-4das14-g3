package com.dynamika.buildwise.budget.service;

import com.dynamika.buildwise.budget.dto.CostEntryRequest;
import com.dynamika.buildwise.budget.dto.CostEntryResponse;
import com.dynamika.buildwise.budget.enums.Category;
import com.dynamika.buildwise.budget.enums.CostSource;
import com.dynamika.buildwise.budget.events.BudgetCostDeleted;
import com.dynamika.buildwise.budget.events.BudgetCostUpserted;
import com.dynamika.buildwise.budget.exception.ConflictException;
import com.dynamika.buildwise.budget.exception.NotFoundException;
import com.dynamika.buildwise.budget.mapper.BudgetMapper;
import com.dynamika.buildwise.budget.model.BudgetLine;
import com.dynamika.buildwise.budget.model.CostEntry;
import com.dynamika.buildwise.budget.repository.BudgetLineRepository;
import com.dynamika.buildwise.budget.repository.CostEntryRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CostEntryService implements ICostEntryService {
    private static final Logger log = LoggerFactory.getLogger(CostEntryService.class);

    private final CostEntryRepository costs;
    private final BudgetLineRepository lines;
    private final BudgetMapper mapper;
    private final ApplicationEventPublisher events;
    private final BudgetLineService budget;

    public CostEntryService(CostEntryRepository costs, BudgetLineRepository lines, BudgetMapper mapper,
                            ApplicationEventPublisher events, BudgetLineService budget) {
        this.costs = costs;
        this.lines = lines;
        this.mapper = mapper;
        this.events = events;
        this.budget = budget;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CostEntryResponse> findAll(UUID lineId) {
        findLine(lineId);
        return costs.findByBudgetLineId(lineId).stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CostEntryResponse findById(UUID lineId, UUID id) {
        return mapper.toResponse(find(lineId, id));
    }

    @Override
    public CostEntryResponse create(UUID lineId, CostEntryRequest request) {
        BudgetLine line = findLine(lineId);
        if (request.eventId() != null && costs.existsByEventId(request.eventId())) {
            throw new ConflictException("eventId déjà utilisé : " + request.eventId());
        }
        CostEntry entry = mapper.toModel(request);
        line.addCostEntry(entry);
        announce(costs.save(entry));
        budget.recheck(line.getProjectId());
        return mapper.toResponse(entry);
    }

    @Override
    public CostEntryResponse update(UUID lineId, UUID id, CostEntryRequest request) {
        CostEntry entry = find(lineId, id);
        if (request.eventId() != null && costs.existsByEventIdAndIdNot(request.eventId(), id)) {
            throw new ConflictException("eventId déjà utilisé : " + request.eventId());
        }
        announce(mapper.update(entry, request));
        budget.recheck(entry.getBudgetLine().getProjectId());
        return mapper.toResponse(entry);
    }

    // orphanRemoval : retiré de la liste de sa ligne, le coût est supprimé.
    @Override
    public void delete(UUID lineId, UUID id) {
        CostEntry entry = find(lineId, id);
        BudgetLine line = entry.getBudgetLine();
        line.removeCostEntry(entry);
        events.publishEvent(new BudgetCostDeleted(id));
        budget.recheck(line.getProjectId());
    }

    // Annonce interne, envoyée à RabbitMQ par events/EventRelay.
    private CostEntry announce(CostEntry entry) {
        events.publishEvent(new BudgetCostUpserted(entry.getId(), entry.getBudgetLine().getId(), entry.getSource(),
                entry.getAmount(), entry.getOccurredAt()));
        return entry;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CostEntryResponse> findByProject(UUID projectId) {
        return costs.findByBudgetLineProjectId(projectId).stream().map(mapper::toResponse).toList();
    }

    // Un message livré deux fois : l'eventId est déjà là, rien n'est ajouté. Montant arrondi au centime (NUMERIC(14,2)).
    @Override
    public boolean addFromEvent(UUID eventId, UUID projectId, CostSource source, BigDecimal amount, Instant occurredAt) {
        if (costs.existsByEventId(eventId)) {
            log.info("événement {} déjà compté, ignoré", eventId);
            return false;
        }
        Category category = source == CostSource.LABOR ? Category.LABOR : Category.MATERIALS;
        // pas encore de ligne : elle est ouverte à 0 DT, sinon la dépense serait perdue sans que personne le voie
        BudgetLine line = lines.findFirstByProjectIdAndCategory(projectId, category)
                .orElseGet(() -> budget.open(projectId, category));
        CostEntry entry = mapper.toModel(new CostEntryRequest(source, amount.setScale(2, RoundingMode.HALF_UP), eventId, occurredAt));
        line.addCostEntry(entry);
        announce(costs.save(entry));
        return true;
    }

    private BudgetLine findLine(UUID lineId) {
        return lines.findById(lineId)
                .orElseThrow(() -> new NotFoundException("ligne de budget introuvable : " + lineId));
    }

    private CostEntry find(UUID lineId, UUID id) {
        findLine(lineId);
        return costs.findByIdAndBudgetLineId(id, lineId)
                .orElseThrow(() -> new NotFoundException("coût introuvable dans cette ligne : " + id));
    }
}
