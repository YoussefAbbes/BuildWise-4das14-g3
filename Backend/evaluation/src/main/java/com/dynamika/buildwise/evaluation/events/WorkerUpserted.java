package com.dynamika.buildwise.evaluation.events;

import java.util.UUID;

/** Copie locale de l'événement publié par workforce : seuls les champs lus (skills est ignoré). */
public record WorkerUpserted(UUID workerId, String fullName, UUID companyId) {}
