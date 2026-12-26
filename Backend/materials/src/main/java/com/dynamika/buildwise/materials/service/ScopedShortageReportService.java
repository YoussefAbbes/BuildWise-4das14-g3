package com.dynamika.buildwise.materials.service;

import com.dynamika.buildwise.materials.client.CompanyScope;
import com.dynamika.buildwise.materials.dto.ShortageReportRequest;
import com.dynamika.buildwise.materials.dto.ShortageReportResponse;
import com.dynamika.buildwise.materials.exception.NotFoundException;
import com.dynamika.buildwise.materials.model.SiteStock;
import com.dynamika.buildwise.materials.repository.SiteStockRepository;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

// Décorateur de ShortageReportService : un appelant limité à son entreprise (CompanyScope) ne voit que ses chantiers.
// Un signalement n'a pas de projectId : son chantier est celui de sa ligne de stock.
@Service
@Primary
public class ScopedShortageReportService implements IShortageReportService {
    private final ShortageReportService inner;
    private final SiteStockRepository stocks;
    private final CompanyScope scope;

    public ScopedShortageReportService(ShortageReportService inner, SiteStockRepository stocks, CompanyScope scope) {
        this.inner = inner;
        this.stocks = stocks;
        this.scope = scope;
    }

    @Override
    public List<ShortageReportResponse> findAll(UUID siteStockId) {
        List<ShortageReportResponse> found = inner.findAll(siteStockId);
        if (!scope.restricted()) {
            return found;
        }
        Set<UUID> mine = mine(found.stream().map(ShortageReportResponse::siteStockId).collect(Collectors.toSet()));
        return found.stream().filter(report -> mine.contains(report.siteStockId())).toList();
    }

    @Override
    public ShortageReportResponse findById(UUID id) {
        ShortageReportResponse report = inner.findById(id);
        if (!allows(report.siteStockId())) {
            throw new NotFoundException("signalement de pénurie introuvable : " + id);
        }
        return report;
    }

    @Override
    public ShortageReportResponse create(ShortageReportRequest request) {
        checkSiteStock(request.siteStockId());
        return inner.create(request);
    }

    @Override
    public ShortageReportResponse update(UUID id, ShortageReportRequest request) {
        checkMine(id);
        checkSiteStock(request.siteStockId());
        return inner.update(id, request);
    }

    @Override
    public void delete(UUID id) {
        checkMine(id);
        inner.delete(id);
    }

    private void checkMine(UUID id) {
        if (scope.restricted()) {
            findById(id);
        }
    }

    private void checkSiteStock(UUID siteStockId) {
        if (!allows(siteStockId)) {
            throw new NotFoundException("stock de chantier introuvable : " + siteStockId);
        }
    }

    private boolean allows(UUID siteStockId) {
        return !scope.restricted() || !mine(Set.of(siteStockId)).isEmpty();
    }

    // Parmi ces lignes de stock, celles des chantiers de l'appelant.
    private Set<UUID> mine(Set<UUID> siteStockIds) {
        return stocks.findAllById(siteStockIds).stream().filter(stock -> scope.allows(stock.projectId()))
                .map(SiteStock::id).collect(Collectors.toSet());
    }
}
