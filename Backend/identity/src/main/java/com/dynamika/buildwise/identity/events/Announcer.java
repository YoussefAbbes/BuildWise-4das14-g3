package com.dynamika.buildwise.identity.events;

import com.dynamika.buildwise.identity.service.UserService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Redit les comptes peu après le démarrage, puis tous les quarts d'heure : notification saura qui prévenir, même installé après eux. */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class Announcer {
    private final UserService users;

    public Announcer(UserService users) {
        this.users = users;
    }

    @Scheduled(initialDelayString = "${buildwise.events.announce-delay:PT15S}", fixedDelayString = "${buildwise.events.announce-every:PT15M}")
    public void announce() {
        users.announceAll();
    }
}
