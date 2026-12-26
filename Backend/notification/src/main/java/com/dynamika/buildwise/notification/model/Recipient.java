package com.dynamika.buildwise.notification.model;

import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

// Copie des comptes d'identity, tenue par les événements : qui prévenir dans une entreprise. userId = l'id Keycloak.
@Document("recipients")
public record Recipient(@Id UUID userId, UUID companyId, String role) {}
