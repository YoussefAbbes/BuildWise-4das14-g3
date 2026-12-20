package com.dynamika.buildwise.workforce.service;

import com.dynamika.buildwise.workforce.dto.TaskDto;
import java.util.Optional;
import java.util.UUID;

public interface IPlanningService {
    Optional<TaskDto> findTask(UUID taskId);
}
