package com.dynamika.buildwise.budget.client;

import feign.RequestInterceptor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Les appels synchrones vers planning.
 * N'existe que si buildwise.sync.enabled=true :
 * sinon aucun client Feign n'est créé et aucun appel ne part.
 */
@Configuration
@ConditionalOnProperty(
        name = "buildwise.sync.enabled",
        havingValue = "true"
)
@EnableFeignClients(clients = PlanningClient.class)
public class SyncConfig {

    // Transmettre le jeton de l'appelant à Planning.
    @Bean
    RequestInterceptor forwardAuthorization() {

        return template -> {

            if (RequestContextHolder.getRequestAttributes()
                    instanceof ServletRequestAttributes attributes) {

                String authorization = attributes.getRequest()
                        .getHeader(HttpHeaders.AUTHORIZATION);

                if (authorization != null) {
                    template.header(
                            HttpHeaders.AUTHORIZATION,
                            authorization
                    );
                }
            }
        };
    }
}