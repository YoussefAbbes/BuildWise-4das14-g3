package com.dynamika.buildwise.evaluation.model;

import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

// Copie locale d'un ouvrier de workforce : son nom et son entreprise, pour filtrer les avis quand workforce est éteint.
// À part de WorkerScore, qui est supprimé avec le dernier avis de l'ouvrier.
@Document("known_workers")
public record KnownWorker(@Id UUID workerId, String fullName, UUID companyId) {}
