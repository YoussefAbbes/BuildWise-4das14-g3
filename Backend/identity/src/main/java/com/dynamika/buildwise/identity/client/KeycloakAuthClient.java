package com.dynamika.buildwise.identity.client;

import com.dynamika.buildwise.identity.dto.TokenResponse;
import com.dynamika.buildwise.identity.exception.InvalidCredentialsException;
import com.dynamika.buildwise.identity.exception.KeycloakUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

/**
 * Connexion d'un utilisateur auprès de Keycloak : obtenir, renouveler et révoquer un jeton.
 * Utilise le client public buildwise-front (le même que l'interface web), pas le compte de service d'identity.
 */
@Component
public class KeycloakAuthClient {
    private static final Logger log = LoggerFactory.getLogger(KeycloakAuthClient.class);
    private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {};

    private final RestClient http;
    private final String oidcUri;
    private final String clientId;

    public KeycloakAuthClient(@Value("${buildwise.keycloak.url}") String url,
                              @Value("${buildwise.keycloak.realm}") String realm,
                              @Value("${buildwise.keycloak.login-client-id}") String clientId) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.http = RestClient.builder().requestFactory(factory).build();
        this.oidcUri = url + "/realms/" + realm + "/protocol/openid-connect";
        this.clientId = clientId;
    }

    public TokenResponse login(String email, String password) {
        MultiValueMap<String, String> form = form("password");
        form.add("username", email);
        form.add("password", password);
        form.add("scope", "openid");
        return token(form, "e-mail ou mot de passe incorrect");
    }

    public TokenResponse refresh(String refreshToken) {
        MultiValueMap<String, String> form = form("refresh_token");
        form.add("refresh_token", refreshToken);
        return token(form, "session expirée ou fermée, reconnectez-vous");
    }

    // Ferme la session Keycloak : le refresh token ne marche plus. L'access token déjà donné reste valable
    // jusqu'à son expiration (15 min) : c'est le principe d'un JWT, il n'est pas vérifié auprès de Keycloak.
    public void logout(String refreshToken) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", clientId);
        form.add("refresh_token", refreshToken);
        try {
            http.post().uri(oidcUri + "/logout").body(form).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.BadRequest | HttpClientErrorException.Unauthorized e) {
            throw new InvalidCredentialsException("session déjà fermée ou jeton invalide");
        } catch (RestClientException e) {
            throw unavailable(e);
        }
    }

    private MultiValueMap<String, String> form(String grantType) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", grantType);
        form.add("client_id", clientId);
        return form;
    }

    // Keycloak répond 400/401 invalid_grant pour un mauvais mot de passe ou un refresh token mort.
    private TokenResponse token(MultiValueMap<String, String> form, String refusedMessage) {
        Map<String, Object> t;
        try {
            t = http.post().uri(oidcUri + "/token").body(form).retrieve().body(JSON);
        } catch (HttpClientErrorException.BadRequest | HttpClientErrorException.Unauthorized e) {
            throw new InvalidCredentialsException(refusedMessage);
        } catch (RestClientException e) {
            throw unavailable(e);
        }
        return new TokenResponse((String) t.get("access_token"), (String) t.get("refresh_token"),
                ((Number) t.get("expires_in")).longValue(), "Bearer");
    }

    private static KeycloakUnavailableException unavailable(RestClientException e) {
        log.warn("Keycloak indisponible : {}", e.toString());
        return new KeycloakUnavailableException("Keycloak indisponible, réessayez plus tard");
    }
}
