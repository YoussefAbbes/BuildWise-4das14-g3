package com.dynamika.buildwise.eureka;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

// L'annuaire : chaque service s'y inscrit, la Gateway et OpenFeign y cherchent les adresses.
// Aucun code : tout est dans application.properties.
@SpringBootApplication
@EnableEurekaServer
public class EurekaApplication {
    public static void main(String[] args) {
        SpringApplication.run(EurekaApplication.class, args);
    }
}
