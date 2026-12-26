package com.dynamika.buildwise.materials.service;

import com.dynamika.buildwise.materials.dto.ShortageReportRequest;
import com.dynamika.buildwise.materials.dto.ShortageReportResponse;
import com.dynamika.buildwise.materials.events.MaterialShortage;
import com.dynamika.buildwise.materials.exception.NotFoundException;
import com.dynamika.buildwise.materials.mapper.MaterialsMapper;
import com.dynamika.buildwise.materials.model.ShortageReport;
import com.dynamika.buildwise.materials.repository.MaterialRepository;
import com.dynamika.buildwise.materials.repository.ShortageReportRepository;
import com.dynamika.buildwise.materials.repository.SiteStockRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

@Service
public class ShortageReportService implements IShortageReportService {
    private final ShortageReportRepository shortages;
    private final SiteStockRepository stocks;
    private final MaterialRepository materials;
    private final MaterialsMapper mapper;
    private final ApplicationEventPublisher events;

    public ShortageReportService(ShortageReportRepository shortages, SiteStockRepository stocks, MaterialRepository materials,
                                 MaterialsMapper mapper, ApplicationEventPublisher events) {
        this.shortages = shortages;
        this.stocks = stocks;
        this.materials = materials;
        this.mapper = mapper;
        this.events = events;
    }

    @Override
    public List<ShortageReportResponse> findAll(UUID siteStockId) {
        List<ShortageReport> found = siteStockId == null ? shortages.findAll() : shortages.findBySiteStockId(siteStockId);
        return found.stream().map(mapper::toResponse).toList();
    }

    @Override
    public ShortageReportResponse findById(UUID id) {
        return mapper.toResponse(find(id));
    }

    // Le mapper crée l'id et met l'heure de création dans reportedAt.
    // Annonce interne : le chantier et le matériau sont ceux de la ligne de stock signalée.
    @Override
    public ShortageReportResponse create(ShortageReportRequest request) {
        checkSiteStock(request.siteStockId());
        ShortageReportResponse saved = mapper.toResponse(shortages.save(mapper.toModel(request)));
        stocks.findById(request.siteStockId()).ifPresent(stock -> materials.findById(stock.materialId()).ifPresent(
                material -> events.publishEvent(new MaterialShortage(stock.projectId(), material.id(), material.name(),
                        material.unit(), request.missingQty()))));
        return saved;
    }

    // La date du signalement ne change pas à la modification.
    @Override
    public ShortageReportResponse update(UUID id, ShortageReportRequest request) {
        ShortageReport old = find(id);
        checkSiteStock(request.siteStockId());
        return mapper.toResponse(shortages.save(mapper.toModel(id, request, old.reportedAt())));
    }

    @Override
    public void delete(UUID id) {
        find(id);
        shortages.deleteById(id);
    }

    private ShortageReport find(UUID id) {
        return shortages.findById(id)
                .orElseThrow(() -> new NotFoundException("signalement de pénurie introuvable : " + id));
    }

    private void checkSiteStock(UUID siteStockId) {
        if (!stocks.existsById(siteStockId)) {
            throw new NotFoundException("stock de chantier introuvable : " + siteStockId);
        }
    }
}
