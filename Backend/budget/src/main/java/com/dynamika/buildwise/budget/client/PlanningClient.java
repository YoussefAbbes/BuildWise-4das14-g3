package com.dynamika.buildwise.budget.client;

import com.dynamika.buildwise.budget.dto.PlanningProgress;
import com.dynamika.buildwise.budget.dto.PlanningProject;
import java.util.List;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

// Disjoncteur Resilience4j nommé d'après cette méthode : PlanningClientprogressUUID.
// N'est créé que si buildwise.sync.enabled=true (voir SyncConfig).
@FeignClient(name = "planning", fallbackFactory = PlanningFallbackFactory.class)
public interface PlanningClient {
    @GetMapping("/projects/{id}/progress")
    PlanningProgress progress(@PathVariable("id") UUID id);

    // Les chantiers d'une entreprise (voir CompanyScope). Disjoncteur : PlanningClientprojectsUUID.
    @GetMapping("/projects")
    List<PlanningProject> projects(@RequestParam("companyId") UUID companyId);
}
