package com.dynamika.buildwise.evaluation.client;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** L'API Groq, offre gratuite limitée en nombre de demandes. Prioritaire dès que GROQ_API_KEY est là. */
@Component
@Order(1)
public class GroqClient extends AiClient {
    private final String model;

    public GroqClient(@Value("${GROQ_API_KEY:}") String key,
                      @Value("${buildwise.ai.groq.model:openai/gpt-oss-120b}") String model,
                      @Value("${buildwise.ai.groq.url:https://api.groq.com/openai}") String url) {
        super("GROQ_API_KEY", key, url, "/v1/chat/completions");
        this.model = model;
    }

    @Override
    protected Consumer<HttpHeaders> headers(String key) {
        return headers -> headers.setBearerAuth(key);
    }

    @Override
    protected Map<String, Object> body(String instructions, String message, Map<String, Object> schema) {
        return Map.of(
                "model", model,
                "max_completion_tokens", 2000,   // réflexion comprise
                "reasoning_effort", "low",
                "include_reasoning", false,
                "messages", List.of(Map.of("role", "system", "content", instructions),
                        Map.of("role", "user", "content", message)),
                "response_format", Map.of("type", "json_schema",
                        "json_schema", Map.of("name", "avis", "strict", true, "schema", schema)));
    }

    @Override
    protected String textOf(JsonNode reply) {
        JsonNode choice = reply.path("choices").path(0);
        String text = choice.path("message").path("content").asString("");
        return choice.path("finish_reason").asString("").equals("stop") && !text.isBlank() ? text : null;
    }
}
