package com.dynamika.buildwise.identity.client;

import com.dynamika.buildwise.identity.enums.Role;
import com.dynamika.buildwise.identity.exception.ConflictException;
import com.dynamika.buildwise.identity.exception.KeycloakUnavailableException;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Les appels à l'API d'administration de Keycloak : créer, modifier et supprimer un compte, changer son mot de passe.
 * Le client identity-service a un compte de service avec les rôles manage-users et view-realm de realm-management.
 */
@Component
public class KeycloakAdminClient {
    private static final Logger log = LoggerFactory.getLogger(KeycloakAdminClient.class);
    private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {};

    private final RestClient http;
    private final String tokenUri;
    private final String adminUrl;
    private final String clientId;
    private final String clientSecret;

    public KeycloakAdminClient(@Value("${buildwise.keycloak.url}") String url,
                               @Value("${buildwise.keycloak.realm}") String realm,
                               @Value("${buildwise.keycloak.client-id}") String clientId,
                               @Value("${buildwise.keycloak.client-secret}") String clientSecret) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.http = RestClient.builder().requestFactory(factory).build();
        this.tokenUri = url + "/realms/" + realm + "/protocol/openid-connect/token";
        this.adminUrl = url + "/admin/realms/" + realm;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    /**
     * Crée le compte avec son rôle et renvoie son id ; 409 si l'e-mail a déjà un compte.
     */
    public String create(String email, String fullName, String password, Role role, UUID companyId) {
        return call(() -> {
            RestClient admin = admin();
            Map<String, Object> roleRepresentation = role(admin, role);   // lu avant : un rôle absent ne crée rien

            Map<String, Object> account = account(email, fullName, companyId);
            account.put("emailVerified", true);
            account.put("enabled", true);
            account.put("credentials", List.of(Map.of("type", "password", "value", password, "temporary", false)));
            URI location = admin.post().uri("/users").body(account).retrieve().toBodilessEntity()
                    .getHeaders().getLocation();
            String id = location.getPath().substring(location.getPath().lastIndexOf('/') + 1);
            try {
                mapRole(admin, HttpMethod.POST, id, roleRepresentation);
            } catch (RuntimeException e) {
                undoCreate(id, e);
                throw e;
            }
            return id;
        });
    }

    /**
     * Keycloak efface tout attribut absent de la requête : on renvoie donc le compte complet.
     * Le nouveau rôle est ajouté avant de retirer l'ancien : après un échec, relancer le PUT suffit.
     */
    public void update(String id, String email, String fullName, Role oldRole, Role newRole, UUID companyId) {
        call(() -> {
            RestClient admin = admin();
            admin.put().uri("/users/{id}", id).body(account(email, fullName, companyId)).retrieve().toBodilessEntity();
            if (oldRole != newRole) {
                mapRole(admin, HttpMethod.POST, id, role(admin, newRole));
                mapRole(admin, HttpMethod.DELETE, id, role(admin, oldRole));
            }
            return null;
        });
    }

    /** Remplace le mot de passe. 400 (HttpClientErrorException) si Keycloak le refuse : l'ancien reste. */
    public void setPassword(String id, String password) {
        call(() -> admin().put().uri("/users/{id}/reset-password", id)
                .body(Map.of("type", "password", "value", password, "temporary", false))
                .retrieve().toBodilessEntity());
    }

    /** Mot de passe changé depuis l'ouverture de cette session, même dans la console Keycloak : elle est fermée. */
    public boolean closeIfPasswordChanged(String userId, String sessionId) {
        return call(() -> {
            RestClient admin = admin();
            long changed = latest(admin.get().uri("/users/{id}/credentials", userId).retrieve().body(LIST),
                    c -> "password".equals(c.get("type")), "createdDate");
            long opened = latest(admin.get().uri("/users/{id}/sessions", userId).retrieve().body(LIST),
                    s -> sessionId.equals(s.get("id")), "start");
            // Keycloak arrondit l'ouverture à la seconde
            if (opened == 0 || changed / 1000 <= opened / 1000) {
                return false;
            }
            admin.delete().uri("/sessions/{id}", sessionId).retrieve().toBodilessEntity();
            return true;
        });
    }

    private static long latest(List<Map<String, Object>> rows, Predicate<Map<String, Object>> wanted, String date) {
        return rows.stream().filter(wanted).mapToLong(r -> ((Number) r.get(date)).longValue()).max().orElse(0);
    }

    /** Ferme toutes ses sessions : les refresh tokens déjà donnés ne marchent plus. */
    public void closeSessions(String id) {
        call(() -> admin().post().uri("/users/{id}/logout", id).retrieve().toBodilessEntity());
    }

    /** Un compte déjà absent de Keycloak n'est pas une erreur. */
    public void delete(String id) {
        call(() -> {
            RestClient admin = admin();
            try {
                admin.delete().uri("/users/{id}", id).retrieve().toBodilessEntity();
            } catch (HttpClientErrorException.NotFound e) {
                log.info("compte déjà absent de Keycloak : {}", id);
            }
            return null;
        });
    }

    /** Compensation : supprime un compte qui vient d'être créé ; un échec ici ne cache pas l'erreur d'origine. */
    public void undoCreate(String id, RuntimeException cause) {
        try {
            delete(id);
        } catch (RuntimeException e) {
            cause.addSuppressed(e);
            log.error("compte Keycloak resté sans profil, à supprimer à la main : {}", id);
        }
    }

    private void mapRole(RestClient admin, HttpMethod method, String id, Map<String, Object> role) {
        admin.method(method).uri("/users/{id}/role-mappings/realm", id).body(List.of(role)).retrieve()
                .toBodilessEntity();
    }

    private Map<String, Object> role(RestClient admin, Role role) {
        return admin.get().uri("/roles/{name}", role.name()).retrieve().body(JSON);
    }

    // Coupe au dernier espace. Keycloak exige les deux noms : sans espace, le même mot sert deux fois.
    private static Map<String, Object> account(String email, String fullName, UUID companyId) {
        String name = fullName.strip();
        int space = name.lastIndexOf(' ');
        Map<String, Object> account = new HashMap<>();
        account.put("username", email);
        account.put("email", email);
        account.put("firstName", space < 0 ? name : name.substring(0, space).strip());
        account.put("lastName", name.substring(space + 1));
        account.put("attributes", Map.of("companyId", List.of(companyId.toString())));
        return account;
    }

    private RestClient admin() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        Map<String, Object> token;
        try {
            token = http.post().uri(tokenUri).body(form).retrieve().body(JSON);
        } catch (RestClientException e) {   // injoignable, mais aussi realm inconnu ou mauvais secret
            throw unavailable(e);
        }
        return http.mutate().baseUrl(adminUrl)
                .defaultHeaders(h -> h.setBearerAuth((String) token.get("access_token"))).build();
    }

    // Les réponses de Keycloak qui ont un sens pour l'appelant ; tout le reste (connexion refusée, délai dépassé,
    // 5xx, droits manquants) devient un 503. Le 400 est traduit par GlobalExceptionHandler.
    private static <T> T call(Supplier<T> action) {
        try {
            return action.get();
        } catch (HttpClientErrorException.BadRequest e) {
            throw e;
        } catch (HttpClientErrorException.Conflict e) {
            throw new ConflictException("un compte Keycloak existe déjà pour cet e-mail");
        } catch (HttpClientErrorException.NotFound e) {
            throw new ConflictException("compte ou rôle introuvable dans Keycloak");
        } catch (RestClientException e) {
            throw unavailable(e);
        }
    }

    // la vraie raison du 503 reste dans le log
    private static KeycloakUnavailableException unavailable(RestClientException e) {
        log.warn("Keycloak indisponible : {}", e.toString());
        return new KeycloakUnavailableException("Keycloak indisponible, réessayez plus tard");
    }
}
