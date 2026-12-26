package com.dynamika.buildwise.materials.events;

import com.dynamika.buildwise.materials.model.SiteStock;
import com.dynamika.buildwise.materials.repository.MaterialRepository;
import com.dynamika.buildwise.materials.repository.SiteStockRepository;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** Compare un stock à son seuil, comme la page Alertes, et l'annonce : à chaque écriture, et tous les quarts d'heure (Announcer). */
@Component
public class StockWatch {
    private final SiteStockRepository stocks;
    private final MaterialRepository materials;
    private final ApplicationEventPublisher events;

    public StockWatch(SiteStockRepository stocks, MaterialRepository materials, ApplicationEventPublisher events) {
        this.stocks = stocks;
        this.materials = materials;
        this.events = events;
    }

    public SiteStock check(SiteStock stock) {
        if (isLow(stock)) {
            materials.findById(stock.materialId()).ifPresent(m -> events.publishEvent(new MaterialLowStock(stock.projectId(),
                    m.id(), m.name(), m.unit(), stock.quantity(), stock.threshold())));
        } else {
            restored(stock.projectId(), stock.materialId());
        }
        return stock;
    }

    public void restored(UUID projectId, UUID materialId) {
        events.publishEvent(new MaterialStockRestored(projectId, materialId));
    }

    public void checkAll() {
        stocks.findAll().stream().filter(StockWatch::isLow).forEach(this::check);
    }

    private static boolean isLow(SiteStock stock) {
        return stock.quantity().compareTo(stock.threshold()) < 0;
    }
}
