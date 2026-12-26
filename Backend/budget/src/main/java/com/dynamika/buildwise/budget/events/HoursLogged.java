package com.dynamika.buildwise.budget.events;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Copie locale de l'événement publié par workforce, avec les seuls champs lus ici ; projectId peut être null. */
public record HoursLogged(UUID projectId, BigDecimal hours, BigDecimal hourlyRate, LocalDate date) {}
