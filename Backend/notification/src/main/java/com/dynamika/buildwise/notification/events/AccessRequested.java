package com.dynamika.buildwise.notification.events;

import java.util.List;
import java.util.UUID;

/** Copie locale de l'événement publié par identity ; adminIds = les comptes Keycloak des administrateurs à prévenir. */
public record AccessRequested(UUID requestId, String companyName, String fullName, List<UUID> adminIds) {}
