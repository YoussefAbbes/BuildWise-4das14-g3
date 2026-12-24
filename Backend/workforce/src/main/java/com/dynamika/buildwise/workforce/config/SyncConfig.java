package com.dynamika.buildwise.workforce.config;

import com.dynamika.buildwise.workforce.client.AuthorizationForwarder;
import com.dynamika.buildwise.workforce.client.PlanningClient;
import com.dynamika.buildwise.workforce.client.PlanningFallbackFactory;
import com.dynamika.buildwise.workforce.service.IPlanningService;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SyncConfig {
    static final String SWITCH = "buildwise.sync.enabled";

    @Configuration
    @ConditionalOnProperty(name = SWITCH, havingValue = "true")
    @EnableFeignClients(clients = PlanningClient.class)
    static class On {
        @Bean
        IPlanningService planningOverFeign(PlanningClient planning) {
            return taskId -> Optional.of(planning.task(taskId));
        }

        @Bean
        PlanningFallbackFactory planningFallbackFactory() {
            return new PlanningFallbackFactory();
        }

        @Bean
        AuthorizationForwarder authorizationForwarder() {
            return new AuthorizationForwarder();
        }
    }

    @Bean
    @ConditionalOnProperty(name = SWITCH, havingValue = "false", matchIfMissing = true)
    IPlanningService planningOff() {
        return taskId -> Optional.empty();
    }
}
