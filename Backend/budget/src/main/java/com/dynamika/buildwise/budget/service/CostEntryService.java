package com.dynamika.buildwise.budget.service;

import com.dynamika.buildwise.budget.dto.CostEntryRequest;
import com.dynamika.buildwise.budget.dto.CostEntryResponse;
import com.dynamika.buildwise.budget.exception.ConflictException;
import com.dynamika.buildwise.budget.exception.NotFoundException;
import com.dynamika.buildwise.budget.mapper.BudgetMapper;
import com.dynamika.buildwise.budget.model.BudgetLine;
import com.dynamika.buildwise.budget.model.CostEntry;
import com.dynamika.buildwise.budget.repository.BudgetLineRepository;
import com.dynamika.buildwise.budget.repository.CostEntryRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.dynamika.buildwise.budget.enums.Category;
import com.dynamika.buildwise.budget.enums.CostSource;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
@Service
@Transactional
public class CostEntryService implements ICostEntryService {
    private static final Logger log =
            LoggerFactory.getLogger(CostEntryService.class);
    private final CostEntryRepository costs;
    private final BudgetLineRepository lines;
    private final BudgetMapper mapper;

    public CostEntryService(CostEntryRepository costs, BudgetLineRepository lines, BudgetMapper mapper) {
        this.costs = costs;
        this.lines = lines;
        this.mapper = mapper;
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
        return mapper.toResponse(costs.save(entry));
    }

    @Override
    public CostEntryResponse update(UUID lineId, UUID id, CostEntryRequest request) {
        CostEntry entry = find(lineId, id);
        if (request.eventId() != null && costs.existsByEventIdAndIdNot(request.eventId(), id)) {
            throw new ConflictException("eventId déjà utilisé : " + request.eventId());
        }
        return mapper.toResponse(mapper.update(entry, request));
    }

    // orphanRemoval : retiré de la liste de sa ligne, le coût est supprimé.
    @Override
    public void delete(UUID lineId, UUID id) {
        CostEntry entry = find(lineId, id);
        entry.getBudgetLine().removeCostEntry(entry);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CostEntryResponse> findByProject(UUID projectId) {
        return costs.findByBudgetLineProjectId(projectId).stream().map(mapper::toResponse).toList();
    }
    // Un message livré deux fois : l'eventId est déjà là, rien n'est ajouté.
// Montant arrondi au centime (NUMERIC(14,2)).
    @Override
    public boolean addFromEvent(
            UUID eventId,
            UUID projectId,
            CostSource source,
            BigDecimal amount) {

        // 1. Vérifier si cet événement a déjà été traité
        if (costs.existsByEventId(eventId)) {
            log.info("événement {} déjà compté, ignoré", eventId);
            return false;
        }

        // 2. Déterminer la catégorie de la ligne de budget
        Category category = source == CostSource.LABOR
                ? Category.LABOR
                : Category.MATERIALS;

        // 3. Chercher une ligne de budget correspondante
        BudgetLine line = lines
                .findFirstByProjectIdAndCategory(projectId, category)
                .orElse(null);

        // 4. Si aucune ligne n'existe, ignorer l'événement
        if (line == null) {
            log.warn(
                    "chantier {} sans ligne de budget {} : coût {} de l'événement {} ignoré",
                    projectId, category, amount, eventId
            );
            return false;
        }

        // 5. Créer le coût à partir des informations reçues
        CostEntry entry = mapper.toModel(
                new CostEntryRequest(
                        source,
                        amount.setScale(2, RoundingMode.HALF_UP),
                        eventId,
                        null
                )
        );

        // 6. Associer et enregistrer le coût
        line.addCostEntry(entry);
        costs.save(entry);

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
