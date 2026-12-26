package com.dynamika.buildwise.materials.service;

import com.dynamika.buildwise.materials.client.ProjectCheck;
import com.dynamika.buildwise.materials.dto.MaterialOrderRequest;
import com.dynamika.buildwise.materials.dto.MaterialOrderResponse;
import com.dynamika.buildwise.materials.dto.MaterialOrderUpdateRequest;
import com.dynamika.buildwise.materials.enums.OrderStatus;
import com.dynamika.buildwise.materials.events.MaterialDelivered;
import com.dynamika.buildwise.materials.exception.ConflictException;
import com.dynamika.buildwise.materials.exception.NotFoundException;
import com.dynamika.buildwise.materials.mapper.MaterialsMapper;
import com.dynamika.buildwise.materials.model.MaterialOrder;
import com.dynamika.buildwise.materials.repository.MaterialOrderRepository;
import com.dynamika.buildwise.materials.repository.MaterialRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

@Service
public class MaterialOrderService implements IMaterialOrderService {
    private final MaterialOrderRepository orders;
    private final MaterialRepository materials;
    private final MaterialsMapper mapper;
    private final ProjectCheck projects;
    private final ApplicationEventPublisher events;

    public MaterialOrderService(MaterialOrderRepository orders, MaterialRepository materials, MaterialsMapper mapper,
                                ProjectCheck projects, ApplicationEventPublisher events) {
        this.orders = orders;
        this.materials = materials;
        this.mapper = mapper;
        this.projects = projects;
        this.events = events;
    }

    @Override
    public List<MaterialOrderResponse> findAll(UUID projectId) {
        List<MaterialOrder> found = projectId == null ? orders.findAll() : orders.findByProjectId(projectId);
        return found.stream().map(mapper::toResponse).toList();
    }

    @Override
    public MaterialOrderResponse findById(UUID id) {
        return orders.findById(id).map(mapper::toResponse)
                .orElseThrow(() -> new NotFoundException("commande introuvable : " + id));
    }

    // Le mapper crée l'id, et une nouvelle commande est toujours ORDERED (voir le mapper).
    // Le chantier est vérifié dans planning si buildwise.sync.enabled=true (sinon ProjectCheck ne fait rien).
    @Override
    public MaterialOrderResponse create(MaterialOrderRequest request) {
        checkMaterial(request.materialId());
        projects.exists(request.projectId());
        return mapper.toResponse(orders.save(mapper.toModel(request)));
    }

    // Le chantier n'est revérifié que s'il change : livrer une commande ne dépend pas de planning.
    // Passer à DELIVERED ajoute la quantité au stock du chantier : voir events/StockOnDelivery.
    @Override
    public MaterialOrderResponse update(UUID id, MaterialOrderUpdateRequest request) {
        MaterialOrderResponse old = findById(id);
        // son stock et son coût sont déjà comptés : la changer les rendrait faux
        if (old.status() == OrderStatus.DELIVERED && !(request.status() == OrderStatus.DELIVERED
                && request.quantity().compareTo(old.quantity()) == 0 && request.materialId().equals(old.materialId())
                && request.projectId().equals(old.projectId()))) {
            throw new ConflictException("une commande livrée ne change plus");
        }
        checkMaterial(request.materialId());
        if (!request.projectId().equals(old.projectId())) {
            projects.exists(request.projectId());
        }
        MaterialOrder order = mapper.toModel(id, request);
        MaterialOrderResponse saved = mapper.toResponse(orders.save(order));
        if (order.status() == OrderStatus.DELIVERED && old.status() != OrderStatus.DELIVERED) {
            announceDelivery(order);
        }
        return saved;
    }

    @Override
    public void delete(UUID id) {
        findById(id);
        orders.deleteById(id);
    }

    private void checkMaterial(UUID materialId) {
        if (!materials.existsById(materialId)) {
            throw new NotFoundException("matériau introuvable : " + materialId);
        }
    }

    // Annonce interne ; events/EventRelay l'envoie à RabbitMQ s'il est activé (sinon rien).
    // Le coût est calculé au prix unitaire actuel du matériau.
    private void announceDelivery(MaterialOrder order) {
        materials.findById(order.materialId()).ifPresent(material -> events.publishEvent(new MaterialDelivered(
                order.projectId(), order.materialId(), order.quantity(), order.quantity().multiply(material.unitPrice()))));
    }
}
