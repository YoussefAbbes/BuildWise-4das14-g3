package com.dynamika.buildwise.budget.dto;

// Réponse de planning GET /projects/{id}/progress (ProjectProgress) :
// seul l'avancement (0 à 100) est lu.
public record PlanningProgress(Integer progress) {}