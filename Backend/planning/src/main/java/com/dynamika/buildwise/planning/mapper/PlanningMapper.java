package com.dynamika.buildwise.planning.mapper;

import com.dynamika.buildwise.planning.dto.PhaseRequest;
import com.dynamika.buildwise.planning.dto.PhaseResponse;
import com.dynamika.buildwise.planning.dto.ProjectRequest;
import com.dynamika.buildwise.planning.dto.ProjectResponse;
import com.dynamika.buildwise.planning.dto.TaskRequest;
import com.dynamika.buildwise.planning.dto.TaskResponse;
import com.dynamika.buildwise.planning.dto.TaskUpdateRequest;
import com.dynamika.buildwise.planning.model.Phase;
import com.dynamika.buildwise.planning.model.Project;
import com.dynamika.buildwise.planning.model.Task;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * Convertit entre les entités (model) et les DTO.
 * MapStruct écrit le code à la compilation (PlanningMapperImpl) : on déclare seulement les méthodes.
 * Spring l'injecte comme un bean.
 *
 * Pas d'id ici : Hibernate le génère à l'enregistrement. Les relations (project, phase) sont posées par le
 * service. À la modification, le service passe l'entité chargée à update(...) et Hibernate enregistre les
 * changements à la fin de la transaction.
 */
@Mapper(componentModel = "spring")
public abstract class PlanningMapper {

    // status absent à la création : PLANNED.
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "phases", ignore = true)
    @Mapping(target = "status", defaultValue = "PLANNED")
    public abstract Project toModel(ProjectRequest request);

    // status absent à la modification : on garde celui déjà enregistré.
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "phases", ignore = true)
    @Mapping(target = "status", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    public abstract Project update(@MappingTarget Project project, ProjectRequest request);

    public abstract ProjectResponse toResponse(Project project);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "project", ignore = true)
    @Mapping(target = "tasks", ignore = true)
    public abstract Phase toModel(PhaseRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "project", ignore = true)
    @Mapping(target = "tasks", ignore = true)
    public abstract Phase update(@MappingTarget Phase phase, PhaseRequest request);

    // À appeler dans la transaction : project est chargé à la demande (LAZY).
    @Mapping(source = "project.id", target = "projectId")
    public abstract PhaseResponse toResponse(Phase phase);

    // Une tâche neuve : 0 %, à faire.
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "phase", ignore = true)
    @Mapping(target = "progress", constant = "0")
    @Mapping(target = "status", constant = "TODO")
    public abstract Task toModel(TaskRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "phase", ignore = true)
    public abstract Task update(@MappingTarget Task task, TaskUpdateRequest request);

    @Mapping(source = "phase.id", target = "phaseId")
    @Mapping(source = "phase.project.id", target = "projectId")
    public abstract TaskResponse toResponse(Task task);
}
