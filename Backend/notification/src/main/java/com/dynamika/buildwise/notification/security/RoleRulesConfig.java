package com.dynamika.buildwise.notification.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Branche RoleRules devant les contrôleurs, seulement si buildwise.security.enabled=true. */
@Configuration
@ConditionalOnProperty(name = "buildwise.security.enabled", havingValue = "true")
public class RoleRulesConfig implements WebMvcConfigurer {
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new RoleRules());
    }
}
