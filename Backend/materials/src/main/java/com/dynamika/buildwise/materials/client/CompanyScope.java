package com.dynamika.buildwise.materials.client;

import com.dynamika.buildwise.materials.dto.PlanningProject;
import com.dynamika.buildwise.materials.exception.NotFoundException;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * Les chantiers que l'appelant peut voir. Limité à son entreprise : un jeton avec companyId, sans le rôle ADMIN.
 * Pas limité : sécurité éteinte, listener RabbitMQ, ADMIN, jeton sans companyId, ou buildwise.sync.enabled=false
 * (pas de PlanningClient : l'entreprise d'un chantier est inconnue, tout reste comme avant).
 * Planning en échec : l'exception de PlanningFallbackFactory remonte, jamais "tout montrer".
 */
@Component
public class CompanyScope {
    private static final String MINE = CompanyScope.class.getName() + ".projects";

    private final ObjectProvider<PlanningClient> planning;

    public CompanyScope(ObjectProvider<PlanningClient> planning) {
        this.planning = planning;
    }

    public boolean restricted() {
        return companyId() != null && planning.getIfAvailable() != null;
    }

    public boolean allows(UUID projectId) {
        return !restricted() || projects().contains(projectId);
    }

    /** NotFoundException si le chantier n'est pas à l'entreprise de l'appelant. */
    public void check(UUID projectId) {
        if (!allows(projectId)) {
            throw new NotFoundException("chantier introuvable : " + projectId);
        }
    }

    // Un seul appel à planning par requête HTTP : la liste est gardée dans la requête, jamais au-delà.
    @SuppressWarnings("unchecked")
    private Set<UUID> projects() {
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        Object known = request == null ? null : request.getAttribute(MINE, RequestAttributes.SCOPE_REQUEST);
        if (known != null) {
            return (Set<UUID>) known;
        }
        Set<UUID> mine = load(companyId());
        if (request != null) {
            request.setAttribute(MINE, mine, RequestAttributes.SCOPE_REQUEST);
        }
        return mine;
    }

    // Un companyId illisible ne donne aucun chantier (et surtout pas tous).
    private Set<UUID> load(String companyId) {
        UUID company;
        try {
            company = UUID.fromString(companyId);
        } catch (IllegalArgumentException e) {
            return Set.of();
        }
        return planning.getObject().projects(company).stream().map(PlanningProject::id).collect(Collectors.toSet());
    }

    // null : appelant non limité.
    private static String companyId() {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken authentication)) {
            return null;
        }
        Jwt jwt = authentication.getToken();
        Object access = jwt.getClaim("realm_access");
        boolean admin = access instanceof Map<?, ?> map && map.get("roles") instanceof Collection<?> roles
                && roles.contains("ADMIN");
        return admin ? null : jwt.getClaimAsString("companyId");
    }
}
