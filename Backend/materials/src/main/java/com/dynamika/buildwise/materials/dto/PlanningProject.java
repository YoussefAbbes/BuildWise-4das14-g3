package com.dynamika.buildwise.materials.dto;

import java.util.UUID;

// Réponse de planning GET /projects/{id} (ProjectResponse) : seul l'id est lu, le reste est ignoré.
public record PlanningProject(UUID id) {}
