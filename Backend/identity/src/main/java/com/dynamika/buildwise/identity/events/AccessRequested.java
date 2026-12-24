package com.dynamika.buildwise.identity.events;

import java.util.List;
import java.util.UUID;

/** Quelqu'un demande un accès. adminIds = les comptes Keycloak des administrateurs, ceux que notification prévient. */
public record AccessRequested(UUID requestId, String companyName, String fullName, List<String> adminIds)
        implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "access.requested";
    }
}
