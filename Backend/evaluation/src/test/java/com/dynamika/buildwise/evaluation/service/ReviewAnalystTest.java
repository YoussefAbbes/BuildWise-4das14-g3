package com.dynamika.buildwise.evaluation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dynamika.buildwise.evaluation.client.ClaudeClient;
import com.dynamika.buildwise.evaluation.client.GroqClient;
import com.dynamika.buildwise.evaluation.dto.ReviewAnalysisRequest;
import com.dynamika.buildwise.evaluation.dto.ReviewAnalysisRequest.Candidate;
import com.dynamika.buildwise.evaluation.dto.ReviewDraft;
import com.dynamika.buildwise.evaluation.exception.UpstreamException;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// Un faux serveur répond à la place de Groq : aucune clé, aucune demande décomptée.
class ReviewAnalystTest {
    private static final UUID ALI = UUID.randomUUID();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private HttpServer groq;
    private volatile int status = 200;
    private volatile String answer, received, authorization;

    @BeforeEach
    void start() throws Exception {
        groq = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        groq.createContext("/v1/chat/completions", exchange -> {
            received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        groq.start();
    }

    @AfterEach
    void stop() {
        groq.stop(0);
    }

    // Claude a aussi une clé mais une adresse morte : s'il était choisi, le test échouerait.
    private ReviewAnalyst analyst(String groqKey, String claudeKey) {
        String url = "http://127.0.0.1:" + groq.getAddress().getPort();
        return new ReviewAnalyst(List.of(new GroqClient(groqKey, "modele-groq", url),
                new ClaudeClient(claudeKey, "modele-claude", "http://127.0.0.1:1")));
    }

    private void groqAnswers(String finishReason, String content) {
        answer = JSON.writeValueAsString(Map.of("choices", List.of(
                Map.of("finish_reason", finishReason, "message", Map.of("role", "assistant", "content", content)))));
    }

    private static ReviewAnalysisRequest sentence() {
        return new ReviewAnalysisRequest("Ali a bien travaillé, sans casque", List.of(new Candidate(ALI, "Ali Ben Salah")));
    }

    @Test
    void groqIsPreferredAndItsAnswerBecomesADraft() {
        groqAnswers("stop", """
                {"ouvrier":1,"qualite":5,"delais":null,"securite":1,"autonomie":null,"proprete":null,"commentaire":"Bien."}""");
        ReviewDraft draft = analyst("cle-groq", "cle-claude").analyse(sentence());

        assertThat(draft.workerId()).isEqualTo(ALI);
        assertThat(draft.marks()).containsExactly(5, null, 1, null, null);
        assertThat(authorization).isEqualTo("Bearer cle-groq");
        JsonNode sent = JSON.readTree(received);
        assertThat(sent.path("model").asString()).isEqualTo("modele-groq");
        JsonNode format = sent.path("response_format").path("json_schema");
        assertThat(format.path("strict").asBoolean()).isTrue();
        // le mode strict de Groq exige que tous les champs soient obligatoires
        assertThat(format.path("schema").path("required").size())
                .isEqualTo(format.path("schema").path("properties").size());
        assertThat(received).contains("1. Ali Ben Salah").doesNotContain(ALI.toString());
    }

    @Test
    void groqFailuresAreExplained() {
        ReviewAnalyst analyst = analyst("cle-groq", "");
        groqAnswers("length", "{\"ouvrier\":1");
        assertThatThrownBy(() -> analyst.analyse(sentence())).hasMessageContaining("reformulez-la");
        answer = "{}";
        status = 401;
        assertThatThrownBy(() -> analyst.analyse(sentence())).hasMessageContaining("GROQ_API_KEY");
        status = 429;
        assertThatThrownBy(() -> analyst.analyse(sentence())).hasMessageContaining("limite");
    }

    @Test
    void withoutAnyKeyItSaysWhatIsMissing() {
        assertThatThrownBy(() -> analyst(" ", "").requireReady()).isInstanceOf(UpstreamException.class)
                .hasMessageContaining("GROQ_API_KEY");
        analyst("", "cle-claude").requireReady();   // Claude seul suffit
    }
}
