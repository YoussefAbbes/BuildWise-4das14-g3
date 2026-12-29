package com.dynamika.buildwise.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

// Le contrôle du jeton allumé (buildwise.security.enabled=true), sans vrai Keycloak :
// un faux serveur publie une clé publique (comme le fait Keycloak), et le test signe ses jetons avec la clé privée.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewaySecurityTests {

    static final RSAKey KEYCLOAK_KEY;
    static final RSAKey OTHER_KEY;
    static final int KEYS_PORT;
    static final int WORKFORCE_PORT;

    static {
        try {
            KEYCLOAK_KEY = new RSAKeyGenerator(2048).keyID("keycloak-key").generate();
            OTHER_KEY = new RSAKeyGenerator(2048).keyID("keycloak-key").generate();   // même nom, autre clé

            HttpServer keys = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            keys.createContext("/", exchange -> {
                byte[] body = new JWKSet(KEYCLOAK_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            keys.start();
            KEYS_PORT = keys.getAddress().getPort();

            // le faux service répond l'en-tête Authorization qu'il a reçu : la Gateway doit transmettre le jeton
            HttpServer workforce = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            workforce.createContext("/", exchange -> {
                String received = exchange.getRequestHeaders().getFirst("Authorization");
                byte[] body = ("workforce saw " + received).getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            workforce.createContext("/v3/api-docs", exchange -> {
                byte[] body = ("{\"openapi\":\"3.1.0\",\"paths\":{\"/workers\":{}},\"components\":{\"securitySchemes\":"
                        + "{\"bearer\":{\"type\":\"http\",\"scheme\":\"bearer\"}}}}").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            workforce.start();
            WORKFORCE_PORT = workforce.getAddress().getPort();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("buildwise.security.enabled", () -> "true");
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> "http://127.0.0.1:" + KEYS_PORT + "/certs");
        registry.add("buildwise.keycloak.url", () -> "http://127.0.0.1:" + KEYS_PORT);   // le faux Keycloak
        registry.add("eureka.client.enabled", () -> "false");
        registry.add("spring.cloud.discovery.client.simple.instances.workforce[0].uri",
                () -> "http://127.0.0.1:" + WORKFORCE_PORT);
    }

    @Value("${local.server.port}") int port;
    final HttpClient http = HttpClient.newHttpClient();

    static String token(RSAKey key, Instant expires) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
                new JWTClaimsSet.Builder().subject("10000000-0000-0000-0000-000000000001")
                        .issueTime(Date.from(expires.minusSeconds(300))).expirationTime(Date.from(expires)).build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    HttpResponse<String> call(String method, String path, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .method(method, method.equals("GET") ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString("{}"));
        if (token != null) request.header("Authorization", "Bearer " + token);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void withoutATokenEveryRouteIs401() throws Exception {
        assertThat(call("GET", "/workers", null).statusCode()).isEqualTo(401);
        assertThat(call("POST", "/workers", null).statusCode()).isEqualTo(401);   // 401, pas 403 : pas de CSRF
        assertThat(call("GET", "/nothing-here", null).statusCode()).isEqualTo(401);
        assertThat(call("GET", "/actuator/gateway/routes", null).statusCode()).isEqualTo(401);
    }

    // Sans jeton : la santé, et la route vers Keycloak (c'est là que le client vient chercher son jeton).
    @Test
    void healthAndKeycloakStayOpen() throws Exception {
        assertThat(call("GET", "/actuator/health", null).statusCode()).isEqualTo(200);
        HttpResponse<String> certs = call("GET", "/realms/buildwise/protocol/openid-connect/certs", null);
        assertThat(certs.statusCode()).isEqualTo(200);
        assertThat(certs.body()).contains("keycloak-key");
        assertThat(call("POST", "/realms/buildwise/protocol/openid-connect/token", null).statusCode()).isEqualTo(200);
        // la console d'administration de Keycloak n'est pas routée
        assertThat(call("GET", "/admin/realms/buildwise/users", null).statusCode()).isEqualTo(401);
    }

    // Jeton signé par Keycloak et encore valable : la requête passe, et le service reçoit le même jeton.
    @Test
    void validTokenPassesAndIsForwardedToTheService() throws Exception {
        String token = token(KEYCLOAK_KEY, Instant.now().plusSeconds(300));
        HttpResponse<String> get = call("GET", "/workers", token);
        assertThat(get.statusCode()).isEqualTo(200);
        assertThat(get.body()).isEqualTo("workforce saw Bearer " + token);
        assertThat(call("POST", "/workers", token).statusCode()).isEqualTo(200);
    }

    // Swagger : « Authorize » demande l'e-mail et le mot de passe, le reste de la description est intact.
    @Test
    void swaggerLogsInThroughKeycloak() throws Exception {
        HttpResponse<String> docs = call("GET", "/docs/workforce", null);
        assertThat(docs.statusCode()).isEqualTo(200);
        assertThat(docs.body()).contains("\"oauth2\"", "/realms/buildwise/protocol/openid-connect/token", "/workers")
                .doesNotContain("\"http\"");
        assertThat(call("GET", "/v3/api-docs/swagger-config", null).body())
                .contains("\"persistAuthorization\":true");
    }

    @Test
    void expiredForgedOrBrokenTokenIs401() throws Exception {
        assertThat(call("GET", "/workers", token(KEYCLOAK_KEY, Instant.now().minusSeconds(120))).statusCode())
                .as("expiré").isEqualTo(401);
        assertThat(call("GET", "/workers", token(OTHER_KEY, Instant.now().plusSeconds(300))).statusCode())
                .as("signé par une autre clé").isEqualTo(401);
        assertThat(call("GET", "/workers", "not-a-token").statusCode()).as("illisible").isEqualTo(401);
    }
}
