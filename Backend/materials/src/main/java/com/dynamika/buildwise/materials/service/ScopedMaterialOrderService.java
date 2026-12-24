package com.dynamika.buildwise.materials.service;

import com.dynamika.buildwise.materials.client.CompanyScope;
import com.dynamika.buildwise.materials.dto.MaterialOrderRequest;
import com.dynamika.buildwise.materials.dto.MaterialOrderResponse;
import com.dynamika.buildwise.materials.dto.MaterialOrderUpdateRequest;
import com.dynamika.buildwise.materials.exception.NotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

// Décorateur de MaterialOrderService : un appelant limité à son entreprise (CompanyScope) ne voit que ses chantiers.
// Le chantier d'une création, ou un nouveau chantier à la modification, est contrôlé par ScopedProjectCheck.
@Service
@Primary
public class ScopedMaterialOrderService implements IMaterialOrderService {
    private final MaterialOrderService inner;
    private final CompanyScope scope;

    public ScopedMaterialOrderService(MaterialOrderService inner, CompanyScope scope) {
        this.inner = inner;
        this.scope = scope;
    }

    @Override
    public List<MaterialOrderResponse> findAll(UUID projectId) {
        return inner.findAll(projectId).stream().filter(order -> scope.allows(order.projectId())).toList();
    }

    @Override
    public MaterialOrderResponse findById(UUID id) {
        MaterialOrderResponse order = inner.findById(id);
        if (!scope.allows(order.projectId())) {
            throw new NotFoundException("commande introuvable : " + id);
        }
        return order;
    }

    @Override
    public MaterialOrderResponse create(MaterialOrderRequest request) {
        return inner.create(request);
    }

    @Override
    public MaterialOrderResponse update(UUID id, MaterialOrderUpdateRequest request) {
        checkMine(id);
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
}
