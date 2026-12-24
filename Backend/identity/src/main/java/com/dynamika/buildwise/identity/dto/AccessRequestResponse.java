package com.dynamika.buildwise.identity.dto;

import com.dynamika.buildwise.identity.enums.AccessRequestStatus;
import com.dynamika.buildwise.identity.enums.Role;
import java.time.Instant;
import java.util.UUID;

/** companyId : l'entreprise qui porte déjà ce nom, null s'il n'y en a pas. */
public record AccessRequestResponse(UUID id, String companyName, String city, UUID companyId, String fullName,
                                    String email, Role role, String message, AccessRequestStatus status,
                                    Instant createdAt, Instant decidedAt) {}
