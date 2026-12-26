package com.dynamika.buildwise.notification.model;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

// userId = l'id Keycloak (le "sub" du jeton) ; type = l'événement d'origine.
// subjectId = la tâche ou l'ouvrier dont parle le message, pour l'ouvrir ; null sinon.
// L'index TTL supprime un message 90 jours après sa création.
@Document("notifications")
@CompoundIndex(name = "user_inbox", def = "{'userId': 1, 'createdAt': -1}")
public record Notification(@Id UUID id, UUID userId, String type, String title, String message, boolean read,
                           UUID subjectId,
                           @Indexed(name = "ttl_90_days", expireAfter = "90d") Instant createdAt) {}
