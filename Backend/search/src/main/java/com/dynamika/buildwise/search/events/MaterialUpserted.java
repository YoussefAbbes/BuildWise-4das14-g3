package com.dynamika.buildwise.search.events;

import java.util.UUID;

/** Copy of the event published by materials (routing key "material.upserted"). */
public record MaterialUpserted(UUID materialId, String name) {}
