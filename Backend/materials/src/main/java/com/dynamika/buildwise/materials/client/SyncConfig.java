package com.dynamika.buildwise.materials.client;

import feign.RequestInterceptor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Les appels synchrones vers planning. N'existe que si buildwise.sync.enabled=true : sinon aucun client Feign
 * n'est créé et aucun appel ne part.
 */
@Configuration
@ConditionalOnProperty(name = "buildwise.sync.enabled", havingValue = "true")
@EnableFeignClients(clients = PlanningClient.class)
public class SyncConfig {

    // Le jeton de l'appelant part avec l'appel à planning. L'appel part sur un thread du disjoncteur, mais OpenFeign
    // y recopie le contexte de la requête (FeignCircuitBreakerInvocationHandler) : la requête reçue reste lisible ici.
    @Bean
    RequestInterceptor forwardAuthorization() {
        return template -> {
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
                String authorization = attributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
                if (authorization != null) {
                    template.header(HttpHeaders.AUTHORIZATION, authorization);
                }
            }
        };
    }
}

