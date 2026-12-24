package com.dynamika.buildwise.search.events;

import java.util.List;
import java.util.UUID;

/** Copie locale de l'événement publié par workforce (clé "worker.upserted"). */
public record WorkerUpserted(UUID workerId, String fullName, List<String> skills, String companyId) {}
