package com.dynamika.buildwise.planning.events;

import com.dynamika.buildwise.planning.enums.Skill;
import com.dynamika.buildwise.planning.enums.TaskStatus;
import java.time.LocalDate;
import java.util.UUID;

/** Une tâche vient d'être créée ou modifiée ; search en garde une copie. */
public record TaskUpserted(UUID taskId, UUID projectId, String projectName, String name, TaskStatus status,
                           Skill requiredSkill, LocalDate plannedEnd, int progress, UUID companyId)
        implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "task.upserted";
    }
}
