package com.dynamika.buildwise.notification.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.DelegatingFilterProxyRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Le contrôle du jeton dans le service lui-même : la Gateway le vérifie déjà, mais un appel direct au service
 * (d'un autre PC du tunnel, d'un autre service) ne passe pas par elle.
 *
 * buildwise.security.enabled=false (valeur par défaut) : le filtre de sécurité n'est pas installé, tout passe
 * sans jeton, exactement comme avant.
 * buildwise.security.enabled=true : sans jeton Keycloak valide, 401 (sauf la santé et Swagger).
 * Un bean par cas : aucun ne connaît l'autre.
 */
@Configuration
public class SecurityConfig {
    private static final String SWITCH = "buildwise.security.enabled";

    // ---------- allumé ----------

    @Bean
    @ConditionalOnProperty(name = SWITCH, havingValue = "true")
    SecurityFilterChain tokenRequired(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())   // pas de cookie de session, donc pas de CSRF
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))
                .build();
    }

    // Le bouton "Authorize" de Swagger : le jeton saisi part avec chaque "Try it out".
    @Bean
    @ConditionalOnProperty(name = SWITCH, havingValue = "true")
    OpenApiCustomizer bearerInSwagger() {
        return api -> {
            if (api.getComponents() == null) {
                api.setComponents(new Components());
            }
            api.getComponents().addSecuritySchemes("bearer",
                    new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT"));
            api.addSecurityItem(new SecurityRequirement().addList("bearer"));
        };
    }

    // ---------- éteint (valeur par défaut) ----------

    // Le filtre de Spring Security n'est pas inscrit dans Tomcat : aucune règle, aucun en-tête, aucun refus d'URL.
    // Sans cela, même "tout autoriser" refuserait (400) des adresses inhabituelles que le service acceptait avant.
    @Bean
    @ConditionalOnProperty(name = SWITCH, havingValue = "false", matchIfMissing = true)
    static BeanPostProcessor securityFilterNotInstalled() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) {
                if (bean instanceof DelegatingFilterProxyRegistrationBean registration) {
                    registration.setEnabled(false);
                }
                return bean;
            }
        };
    }

    // Garde-fou si le filtre est tout de même appliqué (MockMvc dans les tests) : tout autoriser.
    @Bean
    @ConditionalOnProperty(name = SWITCH, havingValue = "false", matchIfMissing = true)
    SecurityFilterChain everythingOpen(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .headers(headers -> headers.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.anyRequest().permitAll())
                .build();
    }
}
