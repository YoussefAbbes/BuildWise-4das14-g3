package com.dynamika.buildwise.materials.client;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

// Décorateur de PlanningProjectCheck : pour un appelant limité à son entreprise, le chantier doit être dans sa liste.
// Être dans la liste prouve aussi qu'il existe : pas de second appel à planning.
@Component
@Primary
@ConditionalOnProperty(name = "buildwise.sync.enabled", havingValue = "true")
public class ScopedProjectCheck implements ProjectCheck {
    private final PlanningProjectCheck inner;
    private final CompanyScope scope;

    public ScopedProjectCheck(PlanningProjectCheck inner, CompanyScope scope) {
        this.inner = inner;
        this.scope = scope;
    }

    @Override
    public void exists(UUID projectId) {
        if (scope.restricted()) {
            scope.check(projectId);
        } else {
            inner.exists(projectId);
        }
    }
}
