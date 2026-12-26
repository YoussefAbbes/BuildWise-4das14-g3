package com.dynamika.buildwise.materials.events;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Redit les stocks bas peu après le démarrage, puis tous les quarts d'heure : ceux d'avant l'installation des alertes comptent aussi. */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class Announcer {
    private final StockWatch stocks;

    public Announcer(StockWatch stocks) {
        this.stocks = stocks;
    }

    @Scheduled(initialDelayString = "${buildwise.events.announce-delay:PT45S}", fixedDelayString = "${buildwise.events.announce-every:PT15M}")
    public void announce() {
        stocks.checkAll();
    }
}
