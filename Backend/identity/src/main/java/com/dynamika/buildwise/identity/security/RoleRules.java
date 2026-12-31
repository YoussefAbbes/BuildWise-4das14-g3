package com.dynamika.buildwise.identity.security;

import com.dynamika.buildwise.identity.enums.Role;
import com.dynamika.buildwise.identity.repository.UserProfileRepository;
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
 * Quel rôle peut faire quoi, vérifié avant chaque méthode de nos contrôleurs. Sans jeton, rien n'est vérifié.
 * Une route sans règle est refusée : une nouvelle route demande une ligne dans RULES.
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
            // la sienne seulement, sauf ADMIN : voir checkOwn
            new Rule(READ, "/companies/*", "une entreprise", Set.of(ADMIN, PM, SITE, ACHATS, DIR)),
            new Rule(READ, "/companies", "la liste des entreprises", Set.of(ADMIN)),
            new Rule(WRITE, "/companies/**", "une entreprise", Set.of(ADMIN)),
            // son propre profil seulement, sauf ADMIN : voir checkOwn
            new Rule(READ, "/users/*", "un utilisateur", Set.of(ADMIN, PM, SITE, ACHATS, DIR)),
            new Rule(READ, "/users", "la liste des utilisateurs", Set.of(ADMIN)),
            new Rule(WRITE, "/users/**", "un utilisateur", Set.of(ADMIN)),
            new Rule(READ, "/registrations/**", "les demandes d'accès", Set.of(ADMIN)),
            new Rule(WRITE, "/registrations/**", "un utilisateur", Set.of(ADMIN)));

    private static final AntPathMatcher PATHS = new AntPathMatcher();

    private final UserProfileRepository users;

    public RoleRules(UserProfileRepository users) {
        this.users = users;
    }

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
        if (!roles.contains(ADMIN)) {
            checkOwn(route, request, token.get());
        }
        return true;
    }

    // Même refus que la ligne existe ou non : rien n'est révélé.
    private void checkOwn(String route, HttpServletRequest request, Jwt token) {
        Map<?, ?> variables = (Map<?, ?>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        String id = String.valueOf(variables.get("id"));
        if (PATHS.match("/companies/*", route) && !id.equalsIgnoreCase(token.getClaimAsString("companyId"))) {
            throw new AccessDeniedException("Vous ne pouvez consulter que votre propre entreprise.");
        }
        if (PATHS.match("/users/*", route) && users.findByKeycloakId(token.getSubject())
                .filter(user -> id.equalsIgnoreCase(user.getId().toString())).isEmpty()) {
            throw new AccessDeniedException("Vous ne pouvez consulter que votre propre profil.");
        }
    }

    /** Le jeton de l'appelant ; vide : sécurité éteinte ou événement RabbitMQ. */
    private static Optional<Jwt> token() {
        return SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken caller
                ? Optional.of(caller.getToken()) : Optional.empty();
    }

    /** Les rôles BuildWise du jeton ; ceux que Keycloak ajoute lui-même sont ignorés. SUPER_ADMIN les a tous. */
    private static List<String> roles(Jwt token) {
        Map<String, Object> realm = token.getClaimAsMap("realm_access");
        return realm != null && realm.get("roles") instanceof Collection<?> roles
                ? LABELS.keySet().stream().filter(r -> roles.contains(SUPER) || roles.contains(r)).toList() : List.of();
    }

    /** Seul un super administrateur donne ce rôle ou touche à un compte qui l'a. Sans jeton, rien n'est vérifié. */
    public static void checkSuperAdmin(Role... roles) {
        if (List.of(roles).contains(Role.SUPER_ADMIN) && token().filter(t -> !isSuperAdmin(t)).isPresent()) {
            throw new AccessDeniedException("Seul un super administrateur peut gérer un compte super administrateur.");
        }
    }

    private static boolean isSuperAdmin(Jwt token) {
        Map<String, Object> realm = token.getClaimAsMap("realm_access");
        return realm != null && realm.get("roles") instanceof Collection<?> roles && roles.contains(SUPER);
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
