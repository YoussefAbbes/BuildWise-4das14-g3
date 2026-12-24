package com.dynamika.buildwise.materials.client;

import com.dynamika.buildwise.materials.dto.PlanningProject;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

// Disjoncteur Resilience4j nommé d'après cette méthode : PlanningClientprojectUUID.
// N'est créé que si buildwise.sync.enabled=true (voir SyncConfig).
@FeignClient(name = "planning", fallbackFactory = PlanningFallbackFactory.class)
public interface PlanningClient {
    @GetMapping("/projects/{id}")
    PlanningProject project(@PathVariable("id") UUID id);
}
