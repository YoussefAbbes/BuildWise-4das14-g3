package com.dynamika.buildwise.planning.dto;

import com.dynamika.buildwise.planning.enums.ProjectStatus;
import java.time.LocalDate;
import java.util.UUID;

public record ProjectResponse(UUID id, UUID companyId, String name, String address, LocalDate startDate,
                              LocalDate endDate, ProjectStatus status) {}
