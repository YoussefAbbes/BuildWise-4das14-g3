package com.dynamika.buildwise.materials.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Quel rôle peut faire quoi. Spring l'appelle avant chaque méthode de nos contrôleurs, qui ne changent pas ;
 * actuator, Swagger et /error ne sont pas concernés.
 * Sans jeton dans le contexte, rien n'est vérifié.
 * Une route sans règle est refusée : une nouvelle route demande une nouvelle ligne dans RULES.
 */
public class RoleRules implements HandlerInterceptor {
    private static final String OURS = "com.dynamika.buildwise";

    private static final String SUPER = "SUPER_ADMIN";
    private static final String ADMIN = "ADMIN";
    private static final String PM = "PROJECT_MANAGER";
    private static final String SITE = "SITE_MANAGER";
    private static final String ACHATS = "PURCHASING_MANAGER";
    private static final String DIR = "EXECUTIVE";

    private static final Map<String, String> LABELS = Map.of(ADMIN, "Administrateur", PM, "Chef de projet",
            SITE, "Chef de chantier", ACHATS, "Responsable achats", DIR, "Direction");

    private static final boolean READ = true;
    private static final boolean WRITE = false;

    /** what : ce que la route manipule, pour le message de refus. */
    private record Rule(boolean read, String path, String what, Set<String> roles) {}

    // La première ligne qui convient décide : les chemins précis avant les généraux.
    private static final List<Rule> RULES = List.of(
            new Rule(READ, "/materials/*/site-stocks/**", "une ligne de stock", Set.of(PM, SITE, ACHATS)),
            new Rule(READ, "/projects/*/material-stock", "le stock d'un chantier", Set.of(PM, SITE, ACHATS)),
            new Rule(READ, "/materials/**", "un matériau", Set.of(PM, SITE, ACHATS, DIR)),
            new Rule(READ, "/material-shortages/**", "un signalement de pénurie", Set.of(PM, SITE, ACHATS)),
            new Rule(READ, "/material-orders/*/delivery-notes/**", "un bon de livraison", Set.of(PM, ACHATS)),
            new Rule(READ, "/material-orders/**", "une commande", Set.of(PM, ACHATS)),
            new Rule(WRITE, "/materials/*/site-stocks/**", "une ligne de stock", Set.of(ACHATS)),
            new Rule(WRITE, "/materials/**", "un matériau", Set.of(ACHATS)),
            new Rule(WRITE, "/material-shortages/**", "un signalement de pénurie", Set.of(SITE)),
            new Rule(WRITE, "/material-orders/*/delivery-notes/**", "un bon de livraison", Set.of(ACHATS)),
            new Rule(WRITE, "/material-orders/**", "une commande", Set.of(ACHATS)));

    private static final AntPathMatcher PATHS = new AntPathMatcher();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Optional<Jwt> token = token();
        if (token.isEmpty() || !(handler instanceof HandlerMethod method)
                || !method.getBeanType().getName().startsWith(OURS)) {
            return true;
        }
        List<String> roles = roles(token.get());
        if (roles.isEmpty()) {
            throw new AccessDeniedException("Votre compte n'a aucun rôle BuildWise : accès refusé.");
        }
        // la route déclarée par le contrôleur ("/x/{id}"), pas l'adresse reçue : rien à contourner
        String route = (String) request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        String verb = request.getMethod();
        boolean read = verb.equals("GET") || verb.equals("HEAD");
        Rule rule = RULES.stream().filter(r -> r.read() == read && PATHS.match(r.path(), route)).findFirst()
                .orElseThrow(() -> new AccessDeniedException("Aucune règle de rôle pour cette route : " + route));
        if (roles.stream().noneMatch(rule.roles()::contains)) {
            throw new AccessDeniedException("Le rôle " + LABELS.get(roles.get(0)) + " ne peut pas " + action(verb)
                    + " " + rule.what() + ".");
        }
        return true;
    }

    /** Le jeton de l'appelant ; vide : sécurité éteinte ou événement RabbitMQ. */
    private static Optional<Jwt> token() {
        return SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken caller
                ? Optional.of(caller.getToken()) : Optional.empty();
    }

    /** Les rôles BuildWise du jeton ; ceux que Keycloak ajoute lui-même sont ignorés. ADMIN l'emporte : refusé partout ici. */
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

    private static String action(String verb) {
        return switch (verb) {
            case "GET", "HEAD" -> "consulter";
            case "POST" -> "créer";
            case "DELETE" -> "supprimer";
            default -> "modifier";
        };
    }
}
