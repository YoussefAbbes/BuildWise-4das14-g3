package com.dynamika.buildwise.workforce.client;

import com.dynamika.buildwise.workforce.dto.TaskDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "planning", fallbackFactory = PlanningFallbackFactory.class)
public interface PlanningClient {
    @GetMapping("/tasks/{id}")
    TaskDto task(@PathVariable("id") java.util.UUID id);
}
