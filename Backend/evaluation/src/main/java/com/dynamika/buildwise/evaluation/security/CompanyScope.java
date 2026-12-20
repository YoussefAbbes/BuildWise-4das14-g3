package com.dynamika.buildwise.evaluation.security;

import com.dynamika.buildwise.evaluation.client.WorkforceClient;
import com.dynamika.buildwise.evaluation.exception.NotFoundException;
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
 * Aucune limite : sécurité éteinte, événement RabbitMQ (pas de jeton), rôle ADMIN, jeton sans companyId.
 */
@Component
public class CompanyScope {
    private final WorkforceClient workforce;

    public CompanyScope(WorkforceClient workforce) {
        this.workforce = workforce;
    }

    /** L'entreprise de l'appelant ; null : aucune limite. */
    public UUID companyId() {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken caller)) {
            return null;
        }
        Jwt token = caller.getToken();
        String companyId = token.getClaimAsString("companyId");
        if (companyId == null || isAdmin(token)) {
            return null;
        }
        try {
            return UUID.fromString(companyId);
        } catch (IllegalArgumentException e) {
            // un companyId illisible ne doit jamais ouvrir l'accès à tout : 403
            throw new AccessDeniedException("companyId illisible dans le jeton");
        }
    }

    /**
     * L'appelant peut-il voir cet ouvrier ? evaluation ne sait pas dans quelle entreprise il est : workforce reçoit
     * le même jeton et répond 404 pour l'ouvrier d'une autre entreprise. workforce éteint : 503, jamais "oui".
     */
    public boolean seesWorker(UUID workerId) {
        if (companyId() == null) {
            return true;   // aucun appel à workforce
        }
        try {
            workforce.worker(workerId);
            return true;
        } catch (NotFoundException e) {
            return false;
        }
    }

    private static boolean isAdmin(Jwt token) {
        Map<String, Object> realm = token.getClaimAsMap("realm_access");
        return realm != null && realm.get("roles") instanceof Collection<?> roles && roles.contains("ADMIN");
    }
}
