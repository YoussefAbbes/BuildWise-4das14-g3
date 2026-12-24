package com.dynamika.buildwise.search.events;

import java.util.UUID;

/** Copy of the fields search reads from planning's project.upserted event. */
public record ProjectUpserted(UUID projectId, String name, String status, String companyId) {}
