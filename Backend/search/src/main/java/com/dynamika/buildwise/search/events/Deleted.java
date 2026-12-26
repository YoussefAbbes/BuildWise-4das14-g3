package com.dynamika.buildwise.search.events;

import java.util.UUID;

/** Copie locale de project.deleted, worker.deleted et material.deleted : le nom de l'événement dit quel index. */
public record Deleted(UUID id) {}
