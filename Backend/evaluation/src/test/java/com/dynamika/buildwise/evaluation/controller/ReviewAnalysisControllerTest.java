package com.dynamika.buildwise.evaluation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

// Un faux serveur répond à la place de l'API Claude : aucun appel payant, aucune clé.
@SpringBootTest(properties = {"buildwise.security.enabled=true", "GROQ_API_KEY=", "ANTHROPIC_API_KEY=cle-de-test"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReviewAnalysisControllerTest {
    private static final String ALI = "a0000000-0000-0000-0000-000000000001";
    private static final String MALEK = "a0000000-0000-0000-0000-000000000002";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static HttpServer claude;
    private static volatile int answerStatus;
    private static volatile String answer, received, receivedKey;

    @Autowired
    MockMvc mvc;

    @DynamicPropertySource
    static void fakeClaude(DynamicPropertyRegistry registry) throws Exception {
        claude = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        claude.createContext("/v1/messages", exchange -> {
            received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            receivedKey = exchange.getRequestHeaders().getFirst("x-api-key");
            byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(answerStatus, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        claude.start();
        registry.add("buildwise.ai.url", () -> "http://127.0.0.1:" + claude.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        claude.stop(0);
    }

    private static void claudeAnswers(String stopReason, String text) {
        answerStatus = 200;
        answer = JSON.writeValueAsString(Map.of("stop_reason", stopReason,
                "content", List.of(Map.of("type", "thinking", "thinking", ""), Map.of("type", "text", "text", text))));
    }

    private static MockHttpServletRequestBuilder ask(String role, String text) {
        return post("/reviews/analyse").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(Map.of("text", text, "workers", List.of(
                        Map.of("id", ALI, "fullName", "Ali Ben Salah"), Map.of("id", MALEK, "fullName", "Malek Chine")))))
                .with(jwt().jwt(t -> t.claim("realm_access", Map.of("roles", List.of(role)))));
    }

    private String analyse(String text) throws Exception {
        var result = mvc.perform(ask("SITE_MANAGER", text)).andExpect(status().isOk()).andReturn();
        result.getAsyncResult(10_000);
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void aSentenceBecomesADraft() throws Exception {
        claudeAnswers("end_turn", """
                {"ouvrier":2,"qualite":5,"delais":4,"securite":2,"autonomie":null,"proprete":null,
                 "commentaire":"Mur soigné, sans casque."}""");
        assertThat(analyse("Malek a bien fait le mur, sans casque")).contains("event:draft",
                "\"workerId\":\"" + MALEK + "\"", "\"marks\":[5,4,2,null,null]", "Mur soigné, sans casque.");
        // les noms partent, les identifiants non
        assertThat(received).contains("2. Malek Chine", "json_schema").doesNotContain(MALEK);
        assertThat(receivedKey).isEqualTo("cle-de-test");
    }

    @Test
    void valuesOutOfRangeAreDropped() throws Exception {
        claudeAnswers("end_turn", """
                {"ouvrier":7,"qualite":9,"delais":0,"securite":3,"autonomie":null,"proprete":-1,"commentaire":"x"}""");
        assertThat(analyse("texte")).contains("\"workerId\":null", "\"marks\":[null,null,3,null,null]");
    }

    @Test
    void aRefusalOrAnErrorIsExplained() throws Exception {
        claudeAnswers("refusal", "");
        assertThat(analyse("texte")).contains("event:failed", "reformulez-la");
        answer = "{}";
        answerStatus = 401;
        assertThat(analyse("texte")).contains("event:failed", "ANTHROPIC_API_KEY");
        answerStatus = 529;
        assertThat(analyse("texte")).contains("event:failed", "très demandée");
    }

    @Test
    void onlySiteManagersAndOnlyWithText() throws Exception {
        mvc.perform(ask("PROJECT_MANAGER", "texte")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail", containsString("Chef de projet")));
        mvc.perform(ask("SITE_MANAGER", " ")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.text").exists());
    }
}
