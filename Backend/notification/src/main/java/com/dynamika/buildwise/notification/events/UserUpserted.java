package com.dynamika.buildwise.notification.events;

import java.util.UUID;

/** Copie locale (identity) : où travaille un compte, et son rôle. Sert aussi pour UserDeleted, qui ne porte que userId. */
public record UserUpserted(UUID userId, UUID companyId, String role) {}
