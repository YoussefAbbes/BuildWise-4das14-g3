package com.dynamika.buildwise.planning.events;

import com.dynamika.buildwise.planning.enums.ProjectStatus;
import java.util.UUID;

/** Un chantier vient d'être créé ou modifié. */
public record ProjectUpserted(UUID projectId, String name, ProjectStatus status, UUID companyId) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "project.upserted";
    }
}
