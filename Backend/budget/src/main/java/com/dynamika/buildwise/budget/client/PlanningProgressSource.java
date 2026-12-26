package com.dynamika.buildwise.budget.client;

import com.dynamika.buildwise.budget.dto.PlanningProgress;
import java.util.OptionalInt;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// Allumé : GET /projects/{id}/progress sur planning ;
// les erreurs viennent de PlanningFallbackFactory.
@Component
@ConditionalOnProperty(
        name = "buildwise.sync.enabled",
        havingValue = "true"
)
public class PlanningProgressSource implements ProgressSource {

    private final PlanningClient planning;

    public PlanningProgressSource(PlanningClient planning) {
        this.planning = planning;
    }

    @Override
    public OptionalInt progress(UUID projectId) {
        PlanningProgress answer = planning.progress(projectId);

        return answer == null || answer.progress() == null
                ? OptionalInt.empty()
                : OptionalInt.of(answer.progress());
    }
}