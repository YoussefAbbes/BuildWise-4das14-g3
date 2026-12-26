package com.dynamika.buildwise.planning.repository;

import com.dynamika.buildwise.planning.enums.TaskStatus;
import com.dynamika.buildwise.planning.model.Task;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TaskRepository extends JpaRepository<Task, UUID> {
    List<Task> findByPhaseId(UUID phaseId);

    // Les tâches d'un chantier, dans l'ordre de ses phases.
    List<Task> findByPhaseProjectIdOrderByPhasePositionAscPlannedEndAsc(UUID projectId);

    List<Task> findByPlannedEndBeforeAndStatusNot(LocalDate day, TaskStatus status);

    long countByPhaseProjectId(UUID projectId);

    long countByPhaseProjectIdAndStatus(UUID projectId, TaskStatus status);

    // La moyenne est faite par la base ; 0 si le chantier n'a aucune tâche.
    @Query("select coalesce(avg(t.progress), 0) from Task t where t.phase.project.id = ?1")
    double averageProgress(UUID projectId);
}
