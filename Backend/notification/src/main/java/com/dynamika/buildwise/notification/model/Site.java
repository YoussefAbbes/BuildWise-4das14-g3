package com.dynamika.buildwise.notification.model;

import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

// Copie des chantiers de planning : une alerte ne porte que l'id du chantier.
@Document("sites")
public record Site(@Id UUID projectId, String name, UUID companyId) {}
