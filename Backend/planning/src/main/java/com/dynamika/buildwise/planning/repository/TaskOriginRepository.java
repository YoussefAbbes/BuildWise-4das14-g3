package com.dynamika.buildwise.planning.repository;

import com.dynamika.buildwise.planning.model.TaskOrigin;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskOriginRepository extends JpaRepository<TaskOrigin, UUID> {
}
