package com.dynamika.buildwise.materials.client;

import java.util.UUID;

/**
 * Vérifier qu'un chantier existe avant de garder son id. Deux versions :
 * PlanningProjectCheck (buildwise.sync.enabled=true, appelle planning) et NoProjectCheck (par défaut, ne fait rien).
 */
public interface ProjectCheck {
    /** NotFoundException si planning ne connaît pas le chantier ; UpstreamException si l'appel échoue. */
    void exists(UUID projectId);
}
