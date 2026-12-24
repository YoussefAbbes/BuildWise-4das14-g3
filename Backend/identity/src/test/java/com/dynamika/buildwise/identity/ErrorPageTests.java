package com.dynamika.buildwise.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

// Un vrai serveur : MockMvc ne passe pas par la page d'erreur interne (/error), où un 400 devenait un 401.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"buildwise.security.enabled=true", "spring.datasource.url=jdbc:h2:mem:erreurs;MODE=MySQL"})
@ActiveProfiles("test")
class ErrorPageTests {
    @LocalServerPort int port;

    int status(String method, String path, String body) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    @Test
    void anUnreadableBodyIs400AndTheRestStaysClosed() throws Exception {
        assertThat(status("POST", "/auth/access-requests", "{illisible")).isEqualTo(400);
        assertThat(status("POST", "/auth/password", "{illisible")).isEqualTo(400);
        assertThat(status("GET", "/users", "")).isEqualTo(401);
        assertThat(status("GET", "/error", "")).isEqualTo(401);
        assertThat(status("GET", "/nimporte/quoi", "")).isEqualTo(401);
    }
}
