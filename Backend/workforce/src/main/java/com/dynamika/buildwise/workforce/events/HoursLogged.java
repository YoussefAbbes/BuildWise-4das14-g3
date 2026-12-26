package com.dynamika.buildwise.workforce.events;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record HoursLogged(UUID projectId, UUID taskId, UUID workerId, BigDecimal hours, BigDecimal hourlyRate,
                          LocalDate date)
        implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "hours.logged";
    }
}
