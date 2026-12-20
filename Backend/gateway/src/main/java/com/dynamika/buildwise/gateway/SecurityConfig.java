package com.dynamika.buildwise.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

/**
 * Le contrôle du jeton. Le client se connecte auprès de Keycloak, reçoit un jeton signé (JWT) et l'envoie
 * dans l'en-tête "Authorization: Bearer ...". La Gateway vérifie la signature avec la clé publique de Keycloak
 * (lue une fois, à l'adresse jwk-set-uri) et la date d'expiration, puis transmet la requête et son jeton au service.
 *
 * buildwise.security.enabled=false (valeur par défaut) : tout passe sans jeton, comme avant.
 * buildwise.security.enabled=true : sans jeton valide, 401 (sauf /actuator/health et /realms/**, la connexion).
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain securityFilterChain(ServerHttpSecurity http,
                                               @Value("${buildwise.security.enabled:false}") boolean enabled) {
        http.csrf(ServerHttpSecurity.CsrfSpec::disable);   // API sans session ni cookie : pas de CSRF
        if (!enabled) {
            return http.authorizeExchange(exchanges -> exchanges.anyExchange().permitAll()).build();
        }
        return http
                .authorizeExchange(exchanges -> exchanges
                        .pathMatchers("/actuator/health", "/actuator/info").permitAll()
                        .pathMatchers("/realms/**").permitAll()   // Keycloak : c'est là qu'on obtient le jeton
                        .pathMatchers("/auth/**").permitAll()     // identity : login, refresh, logout (sans jeton par définition)
                        // la page Swagger et les descriptions des services ; les appels "Try it out" demandent le jeton
                        .pathMatchers("/swagger-ui.html", "/swagger-ui/**", "/webjars/**", "/v3/api-docs/**", "/docs/**").permitAll()
                        .pathMatchers(HttpMethod.OPTIONS).permitAll()   // la question préalable du navigateur (CORS)
                        .anyExchange().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .build();
    }
}
