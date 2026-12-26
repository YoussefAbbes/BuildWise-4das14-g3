package com.dynamika.buildwise.budget.client;

import java.util.OptionalInt;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// Éteint (valeur par défaut) : aucun appel,
// l'avancement est inconnu (la projection vaut alors le dépensé).
@Component
@ConditionalOnProperty(
        name = "buildwise.sync.enabled",
        havingValue = "false",
        matchIfMissing = true
)
public class NoProgressSource implements ProgressSource {

    @Override
    public OptionalInt progress(UUID projectId) {
        return OptionalInt.empty();
    }
}