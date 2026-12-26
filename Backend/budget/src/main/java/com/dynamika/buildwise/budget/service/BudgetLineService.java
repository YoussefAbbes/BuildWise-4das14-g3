package com.dynamika.buildwise.budget.service;

import com.dynamika.buildwise.budget.client.ProgressSource;
import com.dynamika.buildwise.budget.dto.BudgetLineRequest;
import com.dynamika.buildwise.budget.dto.BudgetLineResponse;
import com.dynamika.buildwise.budget.dto.ProjectBudget;
import com.dynamika.buildwise.budget.events.BudgetLineDeleted;
import com.dynamika.buildwise.budget.events.BudgetLineUpserted;
import com.dynamika.buildwise.budget.events.BudgetOverrunRisk;
import com.dynamika.buildwise.budget.exception.NotFoundException;
import com.dynamika.buildwise.budget.mapper.BudgetMapper;
import com.dynamika.buildwise.budget.model.BudgetLine;
import com.dynamika.buildwise.budget.repository.BudgetLineRepository;
import com.dynamika.buildwise.budget.repository.CostEntryRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class BudgetLineService implements IBudgetLineService {
    private static final Logger log = LoggerFactory.getLogger(BudgetLineService.class);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final BudgetLineRepository lines;
    private final CostEntryRepository costs;
    private final BudgetMapper mapper;
    private final ProgressSource progress;
    private final ApplicationEventPublisher events;

    public BudgetLineService(BudgetLineRepository lines, CostEntryRepository costs, BudgetMapper mapper,
                             ProgressSource progress, ApplicationEventPublisher events) {
        this.lines = lines;
        this.costs = costs;
        this.mapper = mapper;
        this.progress = progress;
        this.events = events;
    }

    @Override
    @Transactional(readOnly = true)
    public List<BudgetLineResponse> findAll(UUID projectId) {
        List<BudgetLine> found = projectId == null ? lines.findAll() : lines.findByProjectId(projectId);
        return found.stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BudgetLineResponse findById(UUID id) {
        return mapper.toResponse(find(id));
    }

    // Hibernate génère l'UUID au save.
    @Override
    public BudgetLineResponse create(BudgetLineRequest request) {
        return mapper.toResponse(announce(lines.save(mapper.toModel(request))));
    }

    // L'entité chargée est suivie par Hibernate : les changements sont écrits au commit, sans save.
    @Override
    public BudgetLineResponse update(UUID id, BudgetLineRequest request) {
        return mapper.toResponse(announce(mapper.update(find(id), request)));
    }

    // cascade = ALL + orphanRemoval : les coûts de la ligne partent avec elle.
    @Override
    public void delete(UUID id) {
        lines.delete(find(id));
        events.publishEvent(new BudgetLineDeleted(id));
    }

    // Annonce interne, envoyée à RabbitMQ par events/EventRelay.
    private BudgetLine announce(BudgetLine line) {
        events.publishEvent(new BudgetLineUpserted(line.getId(), line.getProjectId(), line.getCategory(), line.getAmount()));
        return line;
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectBudget budget(UUID projectId) {
        BigDecimal total = lines.total(projectId);
        BigDecimal spent = costs.spent(projectId);
        return new ProjectBudget(projectId, total, spent, total.subtract(spent));
    }

    // Annonce interne ; events/EventRelay l'envoie à RabbitMQ s'il est activé (sinon rien).
    // La projection n'est pas dans ProjectBudget : elle ne sert qu'à cet événement.
    @Override
    @Transactional(readOnly = true)
    public void checkOverrun(UUID projectId) {
        BigDecimal total = lines.total(projectId);
        BigDecimal projection = projection(projectId, costs.spent(projectId));
        if (projection.compareTo(total) > 0) {
            events.publishEvent(new BudgetOverrunRisk(projectId, total, projection, projection.subtract(total)));
        }
    }

    // Coût final estimé = dépensé / avancement. Avancement inconnu (synchro éteinte, 0 %, planning en échec) :
    // le dépensé, qui est le minimum certain du coût final.
    private BigDecimal projection(UUID projectId, BigDecimal spent) {
        try {
            OptionalInt done = progress.progress(projectId);
            if (done.isPresent() && done.getAsInt() > 0) {
                return spent.multiply(HUNDRED).divide(BigDecimal.valueOf(done.getAsInt()), 2, RoundingMode.HALF_UP);
            }
        } catch (RuntimeException e) {
            log.warn("avancement du chantier {} indisponible, projection = dépensé : {}", projectId, e.toString());
        }
        return spent;
    }

    private BudgetLine find(UUID id) {
        return lines.findById(id).orElseThrow(() -> new NotFoundException("ligne de budget introuvable : " + id));
    }
}
