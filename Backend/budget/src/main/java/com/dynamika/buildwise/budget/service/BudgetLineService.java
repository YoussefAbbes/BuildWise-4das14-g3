package com.dynamika.buildwise.budget.service;

import com.dynamika.buildwise.budget.client.ProgressSource;
import com.dynamika.buildwise.budget.dto.BudgetLineRequest;
import com.dynamika.buildwise.budget.dto.BudgetLineResponse;
import com.dynamika.buildwise.budget.dto.ProjectBudget;
import com.dynamika.buildwise.budget.enums.Category;
import com.dynamika.buildwise.budget.events.BudgetLineDeleted;
import com.dynamika.buildwise.budget.events.BudgetLineUpserted;
import com.dynamika.buildwise.budget.events.BudgetOverrunCleared;
import com.dynamika.buildwise.budget.events.BudgetOverrunRisk;
import com.dynamika.buildwise.budget.exception.NotFoundException;
import com.dynamika.buildwise.budget.mapper.BudgetMapper;
import com.dynamika.buildwise.budget.model.BudgetLine;
import com.dynamika.buildwise.budget.model.ProjectProgress;
import com.dynamika.buildwise.budget.repository.BudgetLineRepository;
import com.dynamika.buildwise.budget.repository.CostEntryRepository;
import com.dynamika.buildwise.budget.repository.ProjectProgressRepository;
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
    private static final BigDecimal MARGIN = new BigDecimal("1.05");

    private final BudgetLineRepository lines;
    private final CostEntryRepository costs;
    private final BudgetMapper mapper;
    private final ProgressSource progress;
    private final ProjectProgressRepository known;
    private final ApplicationEventPublisher events;

    public BudgetLineService(BudgetLineRepository lines, CostEntryRepository costs, BudgetMapper mapper,
                             ProgressSource progress, ApplicationEventPublisher events,
                             ProjectProgressRepository known) {
        this.lines = lines;
        this.costs = costs;
        this.mapper = mapper;
        this.progress = progress;
        this.known = known;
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
        BudgetLine saved = announce(lines.save(mapper.toModel(request)));
        recheck(saved.getProjectId());
        return mapper.toResponse(saved);
    }

    // L'entité chargée est suivie par Hibernate : les changements sont écrits au commit, sans save.
    @Override
    public BudgetLineResponse update(UUID id, BudgetLineRequest request) {
        BudgetLine line = find(id);
        UUID before = line.getProjectId();
        announce(mapper.update(line, request));
        recheck(line.getProjectId());
        if (!before.equals(line.getProjectId())) {
            recheck(before);
        }
        return mapper.toResponse(line);
    }

    // cascade = ALL + orphanRemoval : les coûts de la ligne partent avec elle.
    @Override
    public void delete(UUID id) {
        BudgetLine line = find(id);
        lines.delete(line);
        events.publishEvent(new BudgetLineDeleted(id));
        recheck(line.getProjectId());
    }

    /** Une ligne à 0 DT pour une dépense arrivée avant le budget ; le chef de projet en fixe le montant ensuite. */
    public BudgetLine open(UUID projectId, Category category) {
        BudgetLine line = new BudgetLine();
        line.setProjectId(projectId);
        line.setCategory(category);
        line.setAmount(BigDecimal.ZERO);
        return announce(lines.save(line));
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

    // La même règle que la page Alertes : un dépassement commence au-delà de 5 %. Dit aussi quand il est fini.
    @Override
    @Transactional(readOnly = true)
    public void checkOverrun(UUID projectId) {
        check(projectId, progress);
    }

    /** Après une écriture : avec l'avancement déjà annoncé par planning, sans l'appeler une fois de plus. */
    @Transactional(readOnly = true)
    public void recheck(UUID projectId) {
        check(projectId, unknown -> OptionalInt.empty());
    }

    private void check(UUID projectId, ProgressSource source) {
        BigDecimal total = lines.total(projectId);
        BigDecimal projection = projection(projectId, costs.spent(projectId), source);
        if (total.signum() > 0 && projection.compareTo(total.multiply(MARGIN)) > 0) {
            events.publishEvent(new BudgetOverrunRisk(projectId, total, projection, projection.subtract(total)));
        } else {
            events.publishEvent(new BudgetOverrunCleared(projectId));
        }
    }

    /** L'avancement annoncé par planning ; il change l'estimation, donc l'alerte. */
    public void progressed(UUID projectId, int percent) {
        if (known.findById(projectId).filter(p -> p.getProgress() == percent).isEmpty()) {
            known.save(new ProjectProgress(projectId, percent));
            recheck(projectId);
        }
    }

    @Transactional(readOnly = true)
    public void checkAll() {
        lines.projectIds().forEach(this::recheck);
    }

    // Coût final estimé = dépensé / avancement. Avancement inconnu (synchro éteinte, 0 %, planning en échec) :
    // le dépensé, qui est le minimum certain du coût final.
    private BigDecimal projection(UUID projectId, BigDecimal spent, ProgressSource source) {
        try {
            OptionalInt done = known.findById(projectId).map(p -> OptionalInt.of(p.getProgress()))
                    .orElseGet(() -> source.progress(projectId));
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
