package com.dynamika.buildwise.identity.config;

import io.swagger.v3.oas.models.security.SecurityRequirement;
import jakarta.servlet.DispatcherType;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * buildwise.security.enabled=false (valeur par défaut) : seuls /me et /me/** exigent un jeton, le reste est ouvert, comme avant.
 * buildwise.security.enabled=true : sans jeton Keycloak valide, 401 partout, sauf /auth/** (login, refresh, logout :
 * sans jeton par définition), la santé et Swagger.
 * Un bean par cas : aucun ne connaît l'autre.
 */
@Configuration
public class SecurityConfig {
    private static final String SWITCH = "buildwise.security.enabled";

    // ---------- éteint (valeur par défaut) : la configuration d'origine, inchangée ----------

    // Seuls /me et /me/** exigent un jeton. Le reste est ouvert : Swagger et actuator doivent rester accessibles.
    @Bean
    @ConditionalOnProperty(name = SWITCH, havingValue = "false", matchIfMissing = true)
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())   // pas de cookie de session, donc pas de CSRF
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/me", "/me/**").authenticated()
                        .anyRequest().permitAll())
                .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))
                .build();
    }

    // ---------- allumé ----------

    @Bean
    @ConditionalOnProperty(name = SWITCH, havingValue = "true")
    SecurityFilterChain tokenRequired(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        // La page d'erreur interne de Spring (/error) : la requête a déjà passé ce filtre. Sans cette
                        // ligne, un JSON illisible sur /auth/** répond 401 au lieu de 400, et le front croit sa
                        // session finie.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/auth/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))
                .build();
    }

    // Swagger envoie le jeton saisi dans "Authorize" à toutes les routes, plus seulement à /me.
    // (Le schéma "bearer" lui-même est déclaré sur IdentityApplication.)
    @Bean
    @ConditionalOnProperty(name = SWITCH, havingValue = "true")
    OpenApiCustomizer bearerOnEveryRoute() {
        return api -> api.addSecurityItem(new SecurityRequirement().addList("bearer"));
    }
}
