package com.dynamika.buildwise.materials.client;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// Allumé : GET /projects/{id} sur planning ; les erreurs viennent de PlanningFallbackFactory.
@Component
@ConditionalOnProperty(name = "buildwise.sync.enabled", havingValue = "true")
public class PlanningProjectCheck implements ProjectCheck {
    private final PlanningClient planning;

    public PlanningProjectCheck(PlanningClient planning) {
        this.planning = planning;
    }

    @Override
    public void exists(UUID projectId) {
        planning.project(projectId);
    }
}
