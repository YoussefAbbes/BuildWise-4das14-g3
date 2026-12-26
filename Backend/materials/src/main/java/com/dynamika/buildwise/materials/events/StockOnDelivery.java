package com.dynamika.buildwise.materials.events;

import com.dynamika.buildwise.materials.dto.SiteStockRequest;
import com.dynamika.buildwise.materials.mapper.MaterialsMapper;
import com.dynamika.buildwise.materials.model.ShortageReport;
import com.dynamika.buildwise.materials.model.SiteStock;
import com.dynamika.buildwise.materials.repository.ShortageReportRepository;
import com.dynamika.buildwise.materials.repository.SiteStockRepository;
import java.math.BigDecimal;
import java.util.Comparator;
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
    private final StockWatch watch;
    private final ShortageReportRepository shortages;

    public StockOnDelivery(SiteStockRepository stocks, MaterialsMapper mapper, StockWatch watch,
                           ShortageReportRepository shortages) {
        this.stocks = stocks;
        this.mapper = mapper;
        this.watch = watch;
        this.shortages = shortages;
    }

    // Pas encore de ligne pour ce couple (chantier, matériau) : elle est créée, seuil 0 (à régler ensuite par PUT).
    @EventListener
    public void add(MaterialDelivered delivery) {
        SiteStock stock = stocks.findByProjectIdAndMaterialId(delivery.projectId(), delivery.materialId())
                .map(old -> new SiteStock(old.id(), old.projectId(), old.materialId(),
                        old.quantity().add(delivery.quantity()), old.threshold()))
                .orElseGet(() -> mapper.toModel(delivery.materialId(),
                        new SiteStockRequest(delivery.projectId(), delivery.quantity(), BigDecimal.ZERO)));
        stocks.save(stock);
        watch.check(stock);
        settle(stock, delivery.quantity());
    }

    // La livraison couvre les manques signalés, le plus ancien d'abord ; un manque couvert en partie garde le reste.
    private void settle(SiteStock stock, BigDecimal delivered) {
        BigDecimal left = delivered;
        for (ShortageReport s : shortages.findBySiteStockId(stock.id()).stream()
                .sorted(Comparator.comparing(ShortageReport::reportedAt)).toList()) {
            if (left.signum() <= 0) {
                return;
            }
            if (s.missingQty().compareTo(left) <= 0) {
                shortages.deleteById(s.id());
            } else {
                shortages.save(new ShortageReport(s.id(), s.siteStockId(), s.missingQty().subtract(left), s.reportedAt()));
            }
            left = left.subtract(s.missingQty());
        }
    }
}
