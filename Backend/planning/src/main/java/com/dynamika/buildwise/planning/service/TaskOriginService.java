package com.dynamika.buildwise.planning.service;

import com.dynamika.buildwise.planning.dto.TaskOriginResponse;
import com.dynamika.buildwise.planning.exception.NotFoundException;
import com.dynamika.buildwise.planning.model.TaskOrigin;
import com.dynamika.buildwise.planning.repository.TaskOriginRepository;
import com.dynamika.buildwise.planning.repository.TaskRepository;
import com.dynamika.buildwise.planning.security.RoleRules;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * L'origine d'une tâche (auteur, heure) et la règle qui s'en sert : un chef de chantier ne supprime
 * que sa propre tâche, dans les 15 minutes qui suivent sa création. Sans ligne : seul le chef de projet supprime.
 */
@Service
public class TaskOriginService {
    static final Duration DELETE_WINDOW = Duration.ofMinutes(15);

    private final TaskOriginRepository origins;
    private final TaskRepository tasks;

    public TaskOriginService(TaskOriginRepository origins, TaskRepository tasks) {
        this.origins = origins;
        this.tasks = tasks;
    }

    /** À appeler dans la transaction qui crée la tâche. Sans jeton (sécurité éteinte) : rien n'est noté. */
    void record(UUID taskId) {
        RoleRules.token().ifPresent(token ->
                origins.save(new TaskOrigin(tasks.getReferenceById(taskId), token.getSubject(), Instant.now())));
    }

    TaskOriginResponse find(UUID taskId) {
        return origins.findById(taskId)
                .map(origin -> new TaskOriginResponse(origin.getTaskId(), origin.getCreatedBy(), origin.getCreatedAt()))
                .orElseThrow(() -> new NotFoundException("origine inconnue pour la tâche : " + taskId));
    }

    /** 403 si l'appelant n'a pas le droit de supprimer cette tâche. Sans jeton : aucune limite. */
    void checkDeletable(UUID taskId) {
        RoleRules.token().filter(token -> !RoleRules.isProjectManager(token)).ifPresent(token -> {
            TaskOrigin origin = origins.findById(taskId)
                    .filter(o -> o.getCreatedBy().equals(token.getSubject()))
                    .orElseThrow(() -> new AccessDeniedException(
                            "Le rôle Chef de chantier ne peut supprimer que les tâches qu'il a créées."));
            if (Instant.now().isAfter(origin.getCreatedAt().plus(DELETE_WINDOW))) {
                throw new AccessDeniedException("Le rôle Chef de chantier ne peut pas supprimer une tâche plus de "
                        + DELETE_WINDOW.toMinutes() + " minutes après sa création.");
            }
        });
    }
}
