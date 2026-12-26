package com.dynamika.buildwise.workforce.events;

import java.util.UUID;

/** Copie locale de l'événement publié par planning. */
public record TaskDeleted(UUID taskId) {}
