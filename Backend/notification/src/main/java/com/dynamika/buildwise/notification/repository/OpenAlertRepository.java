package com.dynamika.buildwise.notification.repository;

import com.dynamika.buildwise.notification.model.OpenAlert;
import java.util.UUID;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface OpenAlertRepository extends MongoRepository<OpenAlert, String> {
    void deleteByProjectId(UUID projectId);

    void deleteByKeyStartingWith(String prefix);
}
