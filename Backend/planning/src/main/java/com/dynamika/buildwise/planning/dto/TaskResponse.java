package com.dynamika.buildwise.planning.dto;

import com.dynamika.buildwise.planning.enums.Skill;
import com.dynamika.buildwise.planning.enums.TaskStatus;
import java.time.LocalDate;
import java.util.UUID;

// Lu par workforce (la tâche existe-t-elle, est-elle ouverte ?) : ces champs ne changent pas de nom.
public record TaskResponse(UUID id, UUID projectId, UUID phaseId, String name, LocalDate plannedEnd, int progress,
                           TaskStatus status, Skill requiredSkill) {}
