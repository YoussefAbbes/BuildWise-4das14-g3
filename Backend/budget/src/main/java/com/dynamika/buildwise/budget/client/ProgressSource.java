package com.dynamika.buildwise.budget.client;

import java.util.OptionalInt;
import java.util.UUID;

/**
 * L'avancement d'un chantier (0 à 100), pour la projection du coût final.
 * Deux versions :
 * PlanningProgressSource (buildwise.sync.enabled=true, appelle planning)
 * et NoProgressSource (par défaut, vide).
 */
public interface ProgressSource {

    /** Vide si inconnu ; NotFoundException / UpstreamException si l'appel à planning échoue. */
    OptionalInt progress(UUID projectId);
}