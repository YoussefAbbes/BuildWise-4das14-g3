package com.dynamika.buildwise.identity.dto;

import com.dynamika.buildwise.identity.enums.Role;
import java.util.UUID;

public record UserResponse(UUID id, String keycloakId, String email, String fullName, Role role, UUID companyId,
                           String contactEmail) {}
