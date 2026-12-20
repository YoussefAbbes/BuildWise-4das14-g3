package com.dynamika.buildwise.notification.events;

import java.util.UUID;

/** Copie locale de l'événement publié par identity ; userId = l'id du compte Keycloak (le "sub" du jeton). */
public record UserRegistered(UUID userId, String email, UUID companyId) {}
