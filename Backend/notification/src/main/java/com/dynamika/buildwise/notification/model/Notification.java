package com.dynamika.buildwise.notification.model;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

// userId = l'id Keycloak de l'utilisateur (le "sub" du jeton), comme keycloakId dans identity.
// type = l'événement d'origine (BUDGET_OVERRUN_RISK, TASK_BLOCKED...) : un simple texte, chaque service ajoute le sien.
// L'index TTL supprime seul un message 90 jours après sa création ; l'index (userId, createdAt) sert la boîte de réception.
@Document("notifications")
@CompoundIndex(name = "user_inbox", def = "{'userId': 1, 'createdAt': -1}")
public record Notification(@Id UUID id, UUID userId, String type, String title, String message, boolean read,
                           @Indexed(name = "ttl_90_days", expireAfter = "90d") Instant createdAt) {}
