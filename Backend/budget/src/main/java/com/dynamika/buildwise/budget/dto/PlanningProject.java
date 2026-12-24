package com.dynamika.buildwise.budget.dto;

import java.util.UUID;

// Réponse de planning GET /projects (une liste de ProjectResponse) : seul l'id est lu, le reste est ignoré.
public record PlanningProject(UUID id) {}
