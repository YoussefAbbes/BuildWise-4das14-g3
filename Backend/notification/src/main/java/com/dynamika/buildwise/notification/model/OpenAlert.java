package com.dynamika.buildwise.notification.model;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

// Un problème en cours, déjà annoncé : il ne le sera pas une deuxième fois. Effacé quand il est réglé.
@Document("open_alerts")
public record OpenAlert(@Id String key, UUID projectId, Instant since) {}
