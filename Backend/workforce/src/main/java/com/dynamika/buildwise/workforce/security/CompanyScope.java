package com.dynamika.buildwise.workforce.security;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * À quelle entreprise l'appelant est-il limité ? Lu dans son jeton Keycloak (claim companyId).
 * Aucune limite : sécurité éteinte, événement RabbitMQ (pas de jeton), ou rôle ADMIN.
 */
@Component
public class CompanyScope {

    /** L'entreprise de l'appelant ; null : aucune limite. */
    public UUID companyId() {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken caller)) {
            return null;
        }
        Jwt token = caller.getToken();
        String companyId = token.getClaimAsString("companyId");
        if (isAdmin(token)) {
            return null;
        }
        if (companyId == null || companyId.isBlank()) {
            throw new AccessDeniedException("companyId absent du jeton");
        }
        try {
            return UUID.fromString(companyId);
        } catch (IllegalArgumentException e) {
            // un companyId illisible ne doit jamais ouvrir l'accès à tout : 403
            throw new AccessDeniedException("companyId illisible dans le jeton");
        }
    }

    /** L'appelant peut-il voir une ligne de cette entreprise ? */
    public boolean allows(UUID rowCompanyId) {
        UUID companyId = companyId();
        return companyId == null || companyId.equals(rowCompanyId);
    }

    private static boolean isAdmin(Jwt token) {
        Map<String, Object> realm = token.getClaimAsMap("realm_access");
        return realm != null && realm.get("roles") instanceof Collection<?> roles && roles.contains("ADMIN");
    }
}
