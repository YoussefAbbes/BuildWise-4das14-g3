package com.dynamika.buildwise.planning.service;

import com.dynamika.buildwise.planning.dto.ProjectProgress;
import com.dynamika.buildwise.planning.dto.ProjectRequest;
import com.dynamika.buildwise.planning.dto.ProjectResponse;
import java.util.List;
import java.util.UUID;

public interface IProjectService {
    /** companyId null : tous les chantiers. */
    List<ProjectResponse> findAll(UUID companyId);

    ProjectResponse findById(UUID id);

    ProjectResponse create(ProjectRequest request);

    ProjectResponse update(UUID id, ProjectRequest request);

    /** Supprime aussi les phases et les tâches du chantier (cascade). */
    void delete(UUID id);

    /** Moyenne de l'avancement des tâches ; 404 si le chantier n'existe pas. */
    ProjectProgress progress(UUID id);
}
