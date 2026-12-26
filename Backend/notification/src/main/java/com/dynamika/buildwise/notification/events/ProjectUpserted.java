package com.dynamika.buildwise.notification.events;

import java.util.UUID;

/** Copie locale (planning) : le nom et l'entreprise d'un chantier. Sert aussi pour ProjectDeleted, qui ne porte que projectId. */
public record ProjectUpserted(UUID projectId, String name, UUID companyId) {}
