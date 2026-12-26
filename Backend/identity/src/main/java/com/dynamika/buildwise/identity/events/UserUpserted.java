package com.dynamika.buildwise.identity.events;

import com.dynamika.buildwise.identity.enums.Role;
import java.util.UUID;

/** Un compte créé ou modifié : son entreprise et son rôle, pour savoir qui prévenir. userId = l'id du compte Keycloak. */
public record UserUpserted(String userId, UUID companyId, Role role) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "user.upserted";
    }
}
