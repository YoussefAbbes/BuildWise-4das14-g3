package com.dynamika.buildwise.evaluation.events;

import com.dynamika.buildwise.evaluation.service.SafetyWatch;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Redit les notes de sécurité basses peu après le démarrage, puis tous les quarts d'heure : un message perdu est rattrapé. */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class Announcer {
    private final SafetyWatch safety;

    public Announcer(SafetyWatch safety) {
        this.safety = safety;
    }

    @Scheduled(initialDelayString = "${buildwise.events.announce-delay:PT45S}", fixedDelayString = "${buildwise.events.announce-every:PT15M}")
    public void announce() {
        safety.remindAll();
    }
}
