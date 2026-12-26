package com.dynamika.buildwise.notification.config;

import com.dynamika.buildwise.notification.model.Notification;
import com.dynamika.buildwise.notification.repository.NotificationRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("!test")   // les tests tournent sans MongoDB
public class SeedData {
    // Les utilisateurs du realm Keycloak (keycloakId dans identity) : admin, chef de projet, chef de chantier.
    static final UUID ADMIN = UUID.fromString("10000000-0000-0000-0000-000000000001");
    static final UUID CHEF_PROJET = UUID.fromString("10000000-0000-0000-0000-000000000002");
    static final UUID CHEF_CHANTIER = UUID.fromString("10000000-0000-0000-0000-000000000003");

    @Bean
    CommandLineRunner seedNotifications(NotificationRepository repo) {
        return args -> {
            if (repo.count() > 0) return;
            Instant now = Instant.now();
            repo.saveAll(List.of(
                    n(1, CHEF_PROJET, "BUDGET_OVERRUN_RISK", "Budget bientôt dépassé",
                            "Le projet Résidence Les Jasmins a consommé 92 % de son budget.", false, now.minus(2, ChronoUnit.HOURS)),
                    n(2, CHEF_PROJET, "TASK_BLOCKED", "Tâche bloquée",
                            "Coulage de la dalle R+1 bloqué : livraison de béton en retard.", false, now.minus(5, ChronoUnit.HOURS)),
                    n(3, CHEF_PROJET, "REVIEW_ADDED", "Nouvel avis",
                            "Ali Ben Salah a reçu une note de 4/5.", true, now.minus(2, ChronoUnit.DAYS)),
                    n(4, CHEF_CHANTIER, "LOW_STOCK", "Stock faible",
                            "Ciment CEM II : il reste 12 sacs sur le chantier.", false, now.minus(30, ChronoUnit.MINUTES)),
                    n(5, ADMIN, "USER_REGISTERED", "Nouvel utilisateur",
                            "Un compte acheteur a été créé pour votre entreprise.", false, now.minus(1, ChronoUnit.DAYS))));
        };
    }

    private static Notification n(int i, UUID user, String type, String title, String message, boolean read, Instant at) {
        return new Notification(UUID.fromString("b0000000-0000-0000-0000-00000000000" + i), user, type, title, message, read, null, at);
    }
}
