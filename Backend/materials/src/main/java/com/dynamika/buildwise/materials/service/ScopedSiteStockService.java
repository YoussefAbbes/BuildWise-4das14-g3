package com.dynamika.buildwise.materials.service;

import com.dynamika.buildwise.materials.client.CompanyScope;
import com.dynamika.buildwise.materials.dto.SiteStockRequest;
import com.dynamika.buildwise.materials.dto.SiteStockResponse;
import com.dynamika.buildwise.materials.exception.NotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

// Décorateur de SiteStockService : un appelant limité à son entreprise (CompanyScope) ne voit que ses chantiers.
// Le chantier d'une création, ou un nouveau chantier à la modification, est contrôlé par ScopedProjectCheck.
@Service
@Primary
public class ScopedSiteStockService implements ISiteStockService {
    private final SiteStockService inner;
    private final CompanyScope scope;

    public ScopedSiteStockService(SiteStockService inner, CompanyScope scope) {
        this.inner = inner;
        this.scope = scope;
    }

    @Override
    public List<SiteStockResponse> findAll(UUID materialId) {
        return mine(inner.findAll(materialId));
    }

    @Override
    public SiteStockResponse findById(UUID materialId, UUID id) {
        SiteStockResponse stock = inner.findById(materialId, id);
        if (!scope.allows(stock.projectId())) {
            throw new NotFoundException("stock de chantier introuvable : " + id);
        }
        return stock;
    }

    @Override
    public SiteStockResponse create(UUID materialId, SiteStockRequest request) {
        return inner.create(materialId, request);
    }

    @Override
    public SiteStockResponse update(UUID materialId, UUID id, SiteStockRequest request) {
        checkMine(materialId, id);
        return inner.update(materialId, id, request);
    }

    @Override
    public void delete(UUID materialId, UUID id) {
        checkMine(materialId, id);
        inner.delete(materialId, id);
    }

    @Override
    public List<SiteStockResponse> findByProject(UUID projectId) {
        return mine(inner.findByProject(projectId));
    }

    private List<SiteStockResponse> mine(List<SiteStockResponse> found) {
        return found.stream().filter(stock -> scope.allows(stock.projectId())).toList();
    }

    private void checkMine(UUID materialId, UUID id) {
        if (scope.restricted()) {
            findById(materialId, id);
        }
    }
}
