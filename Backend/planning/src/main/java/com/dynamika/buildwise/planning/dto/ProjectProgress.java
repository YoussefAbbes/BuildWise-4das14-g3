package com.dynamika.buildwise.planning.dto;

import java.util.UUID;

// progress = moyenne de l'avancement des tâches (0 sans tâche) ; lu par budget pour sa projection.
public record ProjectProgress(UUID projectId, int progress, long tasks, long done) {}
