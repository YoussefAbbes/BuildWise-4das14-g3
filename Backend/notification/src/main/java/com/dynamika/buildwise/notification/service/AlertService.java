package com.dynamika.buildwise.notification.service;

import com.dynamika.buildwise.notification.model.Notification;
import com.dynamika.buildwise.notification.model.OpenAlert;
import com.dynamika.buildwise.notification.model.Recipient;
import com.dynamika.buildwise.notification.repository.OpenAlertRepository;
import com.dynamika.buildwise.notification.repository.RecipientRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * Prévient les bonnes personnes d'une entreprise, une fois par problème. Les services redisent un problème tous les
 * quarts d'heure tant qu'il dure : l'id de chaque message vient de son sujet, donc le redire n'en crée pas un second.
 */
@Service
public class AlertService {
    private static final Logger log = LoggerFactory.getLogger(AlertService.class);
    private final OpenAlertRepository open;
    private final RecipientRepository recipients;
    private final NotificationService notifications;

    public AlertService(OpenAlertRepository open, RecipientRepository recipients, NotificationService notifications) {
        this.open = open;
        this.recipients = recipients;
        this.notifications = notifications;
    }

    public record Message(String type, String title, String text, UUID subjectId) {}

    /** Un problème qui dure. S'il est réglé (clear) puis revient, il est annoncé de nouveau. */
    public void raise(String key, UUID projectId, UUID companyId, Set<String> roles, Message message) {
        tell(key + "@" + since(key, projectId).toEpochMilli(), companyId, roles, message);
    }

    /** Un fait unique (un signalement) : key le désigne, il n'a pas de fin. */
    public void tell(String key, UUID companyId, Set<String> roles, Message message) {
        List<Recipient> people = recipients.findByCompanyIdAndRoleIn(companyId, roles);
        if (people.isEmpty()) {
            log.warn("personne à prévenir dans l'entreprise {} ({}) : {}", companyId, roles, message.text());
        }
        for (Recipient person : people) {
            UUID id = UUID.nameUUIDFromBytes((person.userId() + "|" + key).getBytes(StandardCharsets.UTF_8));
            notifications.createOnce(new Notification(id, person.userId(), message.type(), message.title(),
                    message.text(), false, message.subjectId(), Instant.now()));
        }
    }

    public void clear(String key) {
        open.deleteById(key);
    }

    public void clearAll(String prefix) {
        open.deleteByKeyStartingWith(prefix);
    }

    public void clearProject(UUID projectId) {
        open.deleteByProjectId(projectId);
    }

    // Deux instances peuvent recevoir le même problème : la première écrit la date, l'autre la relit.
    private Instant since(String key, UUID projectId) {
        return open.findById(key).map(OpenAlert::since).orElseGet(() -> {
            Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);   // la précision que MongoDB garde
            try {
                return open.insert(new OpenAlert(key, projectId, now)).since();
            } catch (DuplicateKeyException other) {
                return open.findById(key).map(OpenAlert::since).orElse(now);
            }
        });
    }
}
