package com.dynamika.buildwise.materials;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dynamika.buildwise.materials.events.MaterialDelivered;
import com.dynamika.buildwise.materials.events.StockOnDelivery;
import com.dynamika.buildwise.materials.events.StockWatch;
import com.dynamika.buildwise.materials.mapper.MaterialsMapper;
import com.dynamika.buildwise.materials.model.ShortageReport;
import com.dynamika.buildwise.materials.model.SiteStock;
import com.dynamika.buildwise.materials.repository.ShortageReportRepository;
import com.dynamika.buildwise.materials.repository.SiteStockRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 20 livrés pour deux manques de 15 puis 10 : le premier est réglé, il reste 5 au second. */
class StockOnDeliveryTests {
    @Test
    void aDeliverySettlesTheOldestShortagesFirst() {
        UUID site = UUID.randomUUID(), cement = UUID.randomUUID(), stock = UUID.randomUUID();
        SiteStockRepository stocks = mock(SiteStockRepository.class);
        ShortageReportRepository shortages = mock(ShortageReportRepository.class);
        ShortageReport first = new ShortageReport(UUID.randomUUID(), stock, new BigDecimal("15"), Instant.parse("2026-12-01T08:00:00Z"));
        ShortageReport second = new ShortageReport(UUID.randomUUID(), stock, new BigDecimal("10"), Instant.parse("2026-12-02T08:00:00Z"));
        when(stocks.findByProjectIdAndMaterialId(site, cement))
                .thenReturn(Optional.of(new SiteStock(stock, site, cement, new BigDecimal("5"), new BigDecimal("10"))));
        when(shortages.findBySiteStockId(stock)).thenReturn(List.of(second, first));

        new StockOnDelivery(stocks, mock(MaterialsMapper.class), mock(StockWatch.class), shortages)
                .add(new MaterialDelivered(site, cement, new BigDecimal("20"), new BigDecimal("100")));

        verify(stocks).save(new SiteStock(stock, site, cement, new BigDecimal("25"), new BigDecimal("10")));
        verify(shortages).deleteById(first.id());
        verify(shortages).save(new ShortageReport(second.id(), stock, new BigDecimal("5"), second.reportedAt()));
        verify(shortages, never()).deleteById(second.id());
    }
}
