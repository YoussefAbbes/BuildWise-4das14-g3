package com.dynamika.buildwise.planning.service;

import com.dynamika.buildwise.planning.dto.PhaseRequest;
import com.dynamika.buildwise.planning.dto.PhaseResponse;
import java.util.List;
import java.util.UUID;

public interface IPhaseService {
    /** Les phases d'un chantier, dans l'ordre ; 404 si le chantier n'existe pas. */
    List<PhaseResponse> findAll(UUID projectId);

    /** 404 si la phase n'existe pas ou appartient à un autre chantier. */
    PhaseResponse findById(UUID projectId, UUID id);

    PhaseResponse create(UUID projectId, PhaseRequest request);

    PhaseResponse update(UUID projectId, UUID id, PhaseRequest request);

    /** Supprime aussi les tâches de la phase (cascade). */
    void delete(UUID projectId, UUID id);
}
