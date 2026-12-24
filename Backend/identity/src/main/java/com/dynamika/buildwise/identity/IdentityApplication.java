package com.dynamika.buildwise.identity;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
@OpenAPIDefinition(info = @Info(title = "BuildWise - identity", version = "1.0",
        description = "Entreprises, profils des utilisateurs et inscriptions"),
        // "/" : "Try it out" appelle l'adresse d'où vient la page Swagger (la Gateway, ou le service en direct)
        servers = @Server(url = "/", description = "Gateway ou service"))
// Le bouton "Authorize" de Swagger : sans lui, GET /me ne pourrait pas y être essayé.
@SecurityScheme(name = "bearer", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class IdentityApplication {
    public static void main(String[] args) {
        SpringApplication.run(IdentityApplication.class, args);
    }
}
