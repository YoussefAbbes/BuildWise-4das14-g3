package com.dynamika.buildwise.materials.client;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// Éteint (valeur par défaut) : aucun appel, le chantier est accepté comme avant.
@Component
@ConditionalOnProperty(name = "buildwise.sync.enabled", havingValue = "false", matchIfMissing = true)
public class NoProjectCheck implements ProjectCheck {
    @Override
    public void exists(UUID projectId) {
    }
}
