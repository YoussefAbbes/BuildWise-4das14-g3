package com.dynamika.buildwise.planning.enums;

// BLOCKED : un matériau manque (plus tard posé par l'événement MaterialShortage, levé par MaterialDelivered).
public enum TaskStatus {
    TODO,
    IN_PROGRESS,
    BLOCKED,
    DONE
}
