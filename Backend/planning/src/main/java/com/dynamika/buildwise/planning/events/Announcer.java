package com.dynamika.buildwise.planning.events;

import com.dynamika.buildwise.planning.service.TaskService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Une tâche devient en retard sans que personne ne l'enregistre : contrôle peu après le démarrage, puis tous les quarts d'heure.
 * Redit aussi les chantiers, pour un service installé après eux. Répéter ne gêne pas : chaque écoute retient ce qu'elle sait déjà.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class Announcer {
    private final TaskService tasks;

    public Announcer(TaskService tasks) {
        this.tasks = tasks;
    }

    @Scheduled(initialDelayString = "${buildwise.events.announce-delay:PT30S}", fixedDelayString = "${buildwise.events.announce-every:PT15M}")
    public void announce() {
        tasks.announceAll();
    }
}
