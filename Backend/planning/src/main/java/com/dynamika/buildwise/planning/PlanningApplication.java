package com.dynamika.buildwise.planning;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
@OpenAPIDefinition(info = @Info(title = "BuildWise - planning", version = "1.0",
        description = "Chantiers, phases, tâches et avancement"),
        // "/" : "Try it out" appelle l'adresse d'où vient la page Swagger (la Gateway, ou le service en direct)
        servers = @Server(url = "/", description = "Gateway ou service"))
public class PlanningApplication {
    public static void main(String[] args) {
        SpringApplication.run(PlanningApplication.class, args);
    }
}
