package com.dynamika.buildwise.identity.events;

import java.util.UUID;

/** Un compte vient d'être créé. userId = l'id du compte Keycloak (le "sub" du jeton), celui que notification utilise. */
public record UserRegistered(String userId, String email, UUID companyId) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "user.registered";
    }
}
