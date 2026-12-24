package com.dynamika.buildwise.notification;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
@OpenAPIDefinition(info = @Info(title = "BuildWise - notification", version = "1.0",
        description = "Boîte de réception de chaque utilisateur et compteur de non-lus"),
        // "/" : "Try it out" appelle l'adresse d'où vient la page Swagger (la Gateway, ou le service en direct)
        servers = @Server(url = "/", description = "Gateway ou service"))
public class NotificationApplication {
    public static void main(String[] args) {
        SpringApplication.run(NotificationApplication.class, args);
    }
}
