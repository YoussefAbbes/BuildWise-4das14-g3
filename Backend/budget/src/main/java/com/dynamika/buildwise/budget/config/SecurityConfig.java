package com.dynamika.buildwise.budget.config;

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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
/**
 * Le contrôle du jeton dans le service lui-même : la Gateway le vérifie déjà,
 * mais un appel direct au service ne passe pas par elle.
 *
 * buildwise.security.enabled=false : aucune règle de sécurité, tout passe
 * sans jeton, exactement comme avant.
 *
 * buildwise.security.enabled=true : sans jeton Keycloak valide, 401.
 */
@Configuration
public class SecurityConfig {

    private static final String SWITCH = "buildwise.security.enabled";

    // ---------- Sécurité activée ----------

    @Bean
    @ConditionalOnProperty(name = SWITCH, havingValue = "true")
    SecurityFilterChain tokenRequired(HttpSecurity http) throws Exception {

        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s ->
                        s.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .authorizeHttpRequests(a -> a
                        .requestMatchers(
                                "/actuator/health",
                                "/actuator/info"
                        ).permitAll()
                        .requestMatchers(
                                "/v3/api-docs/**",
                                "/swagger-ui.html",
                                "/swagger-ui/**"
                        ).permitAll()
                        .anyRequest().authenticated()
                )
                .oauth2ResourceServer(o ->
                        o.jwt(Customizer.withDefaults())
                )
                .build();
    }

    // Le bouton Authorize de Swagger permet de saisir le jeton JWT.
    @Bean
    @ConditionalOnProperty(name = SWITCH, havingValue = "true")
    OpenApiCustomizer bearerInSwagger() {

        return api -> {

            if (api.getComponents() == null) {
                api.setComponents(new Components());
            }

            api.getComponents().addSecuritySchemes(
                    "bearer",
                    new SecurityScheme()
                            .type(SecurityScheme.Type.HTTP)
                            .scheme("bearer")
                            .bearerFormat("JWT")
            );

            api.addSecurityItem(
                    new SecurityRequirement().addList("bearer")
            );
        };
    }

    // ---------- Sécurité désactivée ----------

    // Le filtre Spring Security n'est pas inscrit dans Tomcat.
    @Bean
    @ConditionalOnProperty(
            name = SWITCH,
            havingValue = "false",
            matchIfMissing = true
    )
    static BeanPostProcessor securityFilterNotInstalled() {

        return new BeanPostProcessor() {

            @Override
            public Object postProcessBeforeInitialization(
                    Object bean,
                    String beanName) {

                if (bean instanceof DelegatingFilterProxyRegistrationBean registration) {
                    registration.setEnabled(false);
                }

                return bean;
            }
        };
    }

    // Garde-fou : autoriser toutes les requêtes lorsque la sécurité est désactivée.
    @Bean
    @ConditionalOnProperty(
            name = SWITCH,
            havingValue = "false",
            matchIfMissing = true
    )
    SecurityFilterChain everythingOpen(HttpSecurity http) throws Exception {

        return http
                .csrf(csrf -> csrf.disable())
                .headers(headers -> headers.disable())
                .sessionManagement(s ->
                        s.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .authorizeHttpRequests(a -> a.anyRequest().permitAll())
                .build();
    }
    @Bean
    @ConditionalOnProperty(name = SWITCH, havingValue = "true")
    JwtDecoder jwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}")
            String jwkSetUri,

            @Value("${buildwise.keycloak.issuer-uri}")
            String issuerUri) {

        NimbusJwtDecoder decoder =
                NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();

        decoder.setJwtValidator(
                JwtValidators.createDefaultWithIssuer(issuerUri)
        );

        return decoder;
    }
}