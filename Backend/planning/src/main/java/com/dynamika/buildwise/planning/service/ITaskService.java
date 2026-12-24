package com.dynamika.buildwise.planning.service;

import com.dynamika.buildwise.planning.dto.TaskProgressRequest;
import com.dynamika.buildwise.planning.dto.TaskRequest;
import com.dynamika.buildwise.planning.dto.TaskResponse;
import com.dynamika.buildwise.planning.dto.TaskUpdateRequest;
import java.util.List;
import java.util.UUID;

public interface ITaskService {
    /** phaseId null : toutes les tâches. */
    List<TaskResponse> findAll(UUID phaseId);

    /** Les tâches d'un chantier, dans l'ordre de ses phases ; 404 si le chantier n'existe pas. */
    List<TaskResponse> findByProject(UUID projectId);

    TaskResponse findById(UUID id);

    /** 404 si la phase n'existe pas. */
    TaskResponse create(TaskRequest request);

    TaskResponse update(UUID id, TaskUpdateRequest request);

    /** Change l'avancement et en déduit le statut ; 409 si la tâche est bloquée. */
    TaskResponse updateProgress(UUID id, TaskProgressRequest request);

    void delete(UUID id);
}
