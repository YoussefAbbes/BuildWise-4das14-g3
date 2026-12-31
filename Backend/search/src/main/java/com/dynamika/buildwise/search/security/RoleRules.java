package com.dynamika.buildwise.search.security;

import com.dynamika.buildwise.search.enums.AlertKind;
import com.dynamika.buildwise.search.enums.SearchType;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

public final class RoleRules {
    private static final String SUPER = "SUPER_ADMIN";
    private static final String ADMIN = "ADMIN";
    private static final String PM = "PROJECT_MANAGER";
    private static final String SITE = "SITE_MANAGER";
    private static final String ACHATS = "PURCHASING_MANAGER";
    private static final String DIR = "EXECUTIVE";

    private static final Map<String, String> LABELS = Map.of(ADMIN, "Administrateur", PM, "Chef de projet",
            SITE, "Chef de chantier", ACHATS, "Responsable achats", DIR, "Direction");

    private record Rule(String what, Set<String> readers) {}

    private static final Map<SearchType, Rule> RULES = Map.of(
            SearchType.PROJECTS, new Rule("les chantiers", Set.of(PM, SITE, ACHATS, DIR)),
            SearchType.WORKERS, new Rule("les ouvriers", Set.of(PM, SITE, DIR)),
            SearchType.MATERIALS, new Rule("les matériaux", Set.of(PM, SITE, ACHATS, DIR)),
            SearchType.ALERTS, new Rule("les alertes", Set.of(PM, SITE, ACHATS, DIR)),
            SearchType.TASKS, new Rule("les tâches", Set.of(PM, SITE, DIR)),
            SearchType.BUDGETS, new Rule("les budgets et dépenses", Set.of(PM, DIR)));

    // Une alerte montre un chiffre de sa source : la voit celui qui lit cette source, comme dans la page Alertes.
    private static final Map<AlertKind, Set<String>> ALERT_READERS = Map.of(
            AlertKind.TASK_DELAY, Set.of(PM, SITE, DIR),
            AlertKind.BUDGET_OVERRUN, Set.of(PM, DIR),
            AlertKind.MATERIAL_SHORTAGE, Set.of(PM, SITE, ACHATS),
            AlertKind.WORKER_SAFETY, Set.of(PM, SITE, DIR));

    private RoleRules() {}

    public static List<AlertKind> readableAlerts() {
        List<String> roles = token().map(RoleRules::roles).orElse(List.copyOf(LABELS.keySet()));
        return Stream.of(AlertKind.values()).filter(k -> roles.stream().anyMatch(ALERT_READERS.get(k)::contains)).toList();
    }

    public static boolean mayRead(SearchType type) {
        return token().map(jwt -> roles(jwt).stream().anyMatch(RULES.get(type).readers()::contains)).orElse(true);
    }

    public static void check(SearchType type) {
        if (type != null ? mayRead(type) : RULES.keySet().stream().anyMatch(RoleRules::mayRead)) {
            return;
        }
        List<String> roles = roles(token().orElseThrow());
        throw new AccessDeniedException(roles.isEmpty() ? "Votre compte n'a aucun rôle BuildWise : accès refusé."
                : "Le rôle " + LABELS.get(roles.get(0)) + " ne peut pas "
                        + (type == null ? "faire de recherche." : "consulter " + RULES.get(type).what() + "."));
    }

    public static Optional<Jwt> token() {
        return SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken caller
                ? Optional.of(caller.getToken()) : Optional.empty();
    }

    /** Le super administrateur cherche dans toutes les entreprises. */
    public static boolean isSuperAdmin(Jwt token) {
        Map<String, Object> realm = token.getClaimAsMap("realm_access");
        return realm != null && realm.get("roles") instanceof Collection<?> roles && roles.contains(SUPER);
    }

    private static List<String> roles(Jwt token) {
        Map<String, Object> realm = token.getClaimAsMap("realm_access");
        if (realm == null || !(realm.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        if (roles.contains(SUPER)) {
            return List.copyOf(LABELS.keySet());   // le super administrateur a tous les rôles
        }
        return roles.contains(ADMIN) ? List.of(ADMIN) : LABELS.keySet().stream().filter(roles::contains).toList();
    }
}
