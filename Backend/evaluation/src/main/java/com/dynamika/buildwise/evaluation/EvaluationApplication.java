package com.dynamika.buildwise.evaluation;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
@EnableCaching
@EnableFeignClients
@OpenAPIDefinition(info = @Info(title = "BuildWise - evaluation", version = "1.0",
        description = "Avis sur les ouvriers et notes moyennes"),
        // "/" : "Try it out" appelle l'adresse d'où vient la page Swagger (la Gateway, ou le service en direct)
        servers = @Server(url = "/", description = "Gateway ou service"))
public class EvaluationApplication {
    public static void main(String[] args) {
        SpringApplication.run(EvaluationApplication.class, args);
    }
}
