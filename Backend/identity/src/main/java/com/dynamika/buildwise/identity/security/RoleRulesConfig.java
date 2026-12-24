package com.dynamika.buildwise.identity.security;

import com.dynamika.buildwise.identity.repository.UserProfileRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Branche RoleRules devant les contrôleurs, seulement si buildwise.security.enabled=true. */
@Configuration
@ConditionalOnProperty(name = "buildwise.security.enabled", havingValue = "true")
public class RoleRulesConfig implements WebMvcConfigurer {
    private final UserProfileRepository users;

    public RoleRulesConfig(UserProfileRepository users) {
        this.users = users;
    }

    // /me et /auth restent ouverts à tous les comptes, même sans rôle
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new RoleRules(users)).excludePathPatterns("/me/**", "/auth/**");
    }
}
