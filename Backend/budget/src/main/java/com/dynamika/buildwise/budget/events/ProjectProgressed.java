package com.dynamika.buildwise.budget.events;

import java.util.UUID;

/** Copie locale de l'événement publié par planning ; progress = l'avancement du chantier, en %. */
public record ProjectProgressed(UUID projectId, Integer progress) {}
