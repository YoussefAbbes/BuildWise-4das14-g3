package com.dynamika.buildwise.search.events;

import java.time.LocalDate;
import java.util.UUID;

public record TaskUpserted(UUID taskId, UUID projectId, String projectName, String name, String status,
                           String requiredSkill, LocalDate plannedEnd, int progress, String companyId) {}
