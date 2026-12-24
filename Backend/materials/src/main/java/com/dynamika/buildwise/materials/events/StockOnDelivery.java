package com.dynamika.buildwise.materials.events;

import com.dynamika.buildwise.materials.dto.SiteStockRequest;
import com.dynamika.buildwise.materials.mapper.MaterialsMapper;
import com.dynamika.buildwise.materials.model.SiteStock;
import com.dynamika.buildwise.materials.repository.SiteStockRepository;
import java.math.BigDecimal;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Une commande livrée entre dans le stock du chantier. Écoute l'annonce interne de MaterialOrderService, faite au seul
 * passage à DELIVERED : ne dépend pas de RabbitMQ (buildwise.events.enabled).
 */
@Component
public class StockOnDelivery {
    private final SiteStockRepository stocks;
    private final MaterialsMapper mapper;

    public StockOnDelivery(SiteStockRepository stocks, MaterialsMapper mapper) {
        this.stocks = stocks;
        this.mapper = mapper;
    }

    // Pas encore de ligne pour ce couple (chantier, matériau) : elle est créée, seuil 0 (à régler ensuite par PUT).
    // ponytail: quitter DELIVERED ne retire pas la quantité (et re-livrer l'ajoute encore) ; compter par commande si besoin.
    // ponytail: lecture puis écriture sans transaction ni $inc, deux livraisons simultanées peuvent n'en compter qu'une.
    @EventListener
    public void add(MaterialDelivered delivery) {
        SiteStock stock = stocks.findByProjectIdAndMaterialId(delivery.projectId(), delivery.materialId())
                .map(old -> new SiteStock(old.id(), old.projectId(), old.materialId(),
                        old.quantity().add(delivery.quantity()), old.threshold()))
                .orElseGet(() -> mapper.toModel(delivery.materialId(),
                        new SiteStockRequest(delivery.projectId(), delivery.quantity(), BigDecimal.ZERO)));
        stocks.save(stock);
    }
}
