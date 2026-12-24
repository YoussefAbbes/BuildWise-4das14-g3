package com.dynamika.buildwise.identity.dto;

import com.dynamika.buildwise.identity.enums.LinkPurpose;
import java.time.Instant;

public record LinkInfoResponse(String fullName, String email, LinkPurpose purpose, Instant expiresAt) {}
