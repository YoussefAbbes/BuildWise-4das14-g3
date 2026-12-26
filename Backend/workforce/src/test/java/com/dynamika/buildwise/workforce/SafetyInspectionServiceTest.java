package com.dynamika.buildwise.workforce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dynamika.buildwise.workforce.service.SafetyInspectionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

// Un faux modèle local et un faux assistant ; aucun autre service.
class SafetyInspectionServiceTest {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String FOUND = """
            {"people":[{"evidence":"tête nue","helmet":"MISSING","vest":"PRESENT"}],
             "hazards":[{"evidence":"fers au sol","label":"Fers à béton exposés","severity":"HIGH"},
                        {"evidence":"encore","label":"Fers à béton exposés","severity":"LOW"},
                        {"evidence":"Autre danger","label":"Autre danger","severity":"LOW"}],
             "uncertainties":[],"summary":"Un ouvrier."%s}""";
    final AtomicReference<JsonNode> toModel = new AtomicReference<>(), toAssistant = new AtomicReference<>();
    final AtomicReference<String> token = new AtomicReference<>();
    HttpServer server;
    int modelStatus = 200, assistantStatus = 200;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            toModel.set(JSON.readTree(exchange.getRequestBody()));
            var answer = JSON.createObjectNode();
            answer.putArray("choices").addObject().putObject("message").put("content", FOUND.formatted(""));
            byte[] body = JSON.writeValueAsBytes(answer);
            exchange.sendResponseHeaders(modelStatus, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/assistant/safety-inspections", exchange -> {
            toAssistant.set(JSON.readTree(exchange.getRequestBody()));
            token.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = FOUND.formatted(",\"model\":\"Grand modèle\"").getBytes("UTF-8");
            exchange.sendResponseHeaders(assistantStatus, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    SafetyInspectionService service(boolean enabled, boolean withAssistant) {
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        return new SafetyInspectionService(JSON, enabled, url, "petit modèle", Duration.ofSeconds(5), withAssistant ? url : "");
    }

    static byte[] photo(int width, int height) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    @Test
    void theLocalModelAnswersAloneAndItsEmptyHazardsAreDropped() throws Exception {
        var result = service(true, true).analyze(photo(2048, 512), "image/png", "Bearer t");
        assertThat(result.model()).isEqualTo("petit modèle");
        assertThat(result.hazards()).extracting(h -> h.evidence()).containsExactly("fers au sol");
        assertThat(result.manualReviewRequired()).isTrue();
        assertThat(toAssistant.get()).isNull();
        // image d'abord, réduite à 1024
        String url = toModel.get().at("/messages/0/content/0/image_url/url").asText();
        assertThat(url).startsWith("data:image/jpeg;base64,");
        var sent = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(url.substring(url.indexOf(',') + 1))));
        assertThat(new int[] {sent.getWidth(), sent.getHeight()}).containsExactly(1024, 256);
    }

    @Test
    void theAssistantTakesOverWithTheCallersToken() throws Exception {
        modelStatus = 503;
        byte[] photo = photo(64, 64);
        var result = service(true, true).analyze(photo, "image/png", "Bearer t");
        assertThat(result.model()).isEqualTo("Grand modèle");
        assertThat(token.get()).isEqualTo("Bearer t");
        assertThat(Base64.getDecoder().decode(toAssistant.get().path("data").asText())).isEqualTo(photo);
        // modèle local pas installé : l'assistant directement
        assertThat(service(false, true).analyze(photo, "image/png", "Bearer t").model()).isEqualTo("Grand modèle");
    }

    @Test
    void withoutAnyAnswerTheUserIsToldToCheckByHand() throws Exception {
        modelStatus = 503;
        assistantStatus = 429;
        byte[] photo = photo(64, 64);
        assertThatThrownBy(() -> service(true, true).analyze(photo, "image/png", null))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Vérifiez la photo vous-même");
        // sans relais configuré, la raison du modèle reste celle affichée
        assertThatThrownBy(() -> service(true, false).analyze(photo, "image/png", null)).hasMessageContaining("cours de chargement");
    }
}
