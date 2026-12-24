package com.dynamika.buildwise.planning.repository;

import com.dynamika.buildwise.planning.model.Phase;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhaseRepository extends JpaRepository<Phase, UUID> {
    List<Phase> findByProjectIdOrderByPosition(UUID projectId);

    // Une phase n'est trouvée que dans son propre chantier.
    Optional<Phase> findByIdAndProjectId(UUID id, UUID projectId);
}
