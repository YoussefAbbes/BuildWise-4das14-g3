package com.dynamika.buildwise.workforce.events;

import com.dynamika.buildwise.workforce.enums.Skill;
import java.util.Set;
import java.util.UUID;

public record WorkerUpserted(UUID workerId, String fullName, Set<Skill> skills) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "worker.upserted";
    }
}
