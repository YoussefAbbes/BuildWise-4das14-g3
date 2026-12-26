package com.dynamika.buildwise.evaluation.client;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** L'API Claude (Anthropic), payante. Utilisée si ANTHROPIC_API_KEY est là et GROQ_API_KEY absente. */
@Component
@Order(2)
public class ClaudeClient extends AiClient {
    private final String model;

    // Valeurs par défaut ici : application.properties n'a pas à changer.
    public ClaudeClient(@Value("${ANTHROPIC_API_KEY:}") String key,
                        @Value("${buildwise.ai.model:claude-opus-5-6}") String model,
                        @Value("${buildwise.ai.url:https://api.anthropic.com}") String url) {
        super("ANTHROPIC_API_KEY", key, url, "/v1/messages");
        this.model = model;
    }

    @Override
    protected Consumer<HttpHeaders> headers(String key) {
        return headers -> {
            headers.set("x-api-key", key);
            headers.set("anthropic-version", "2026-10-21");
            headers.set("anthropic-beta", "server-side-fallback-2026-07-01");
        };
    }

    @Override
    protected Map<String, Object> body(String instructions, String message, Map<String, Object> schema) {
        return Map.of(
                "model", model,
                "max_tokens", 4000,   // réflexion comprise
                "system", instructions,
                "messages", List.of(Map.of("role", "user", "content", message)),
                "output_config", Map.of("effort", "low", "format", Map.of("type", "json_schema", "schema", schema)),
                // une demande refusée à tort par un filtre est rejouée sur un autre modèle, dans le même appel
                "fallbacks", "default");
    }

    @Override
    protected String textOf(JsonNode reply) {
        if (!reply.path("stop_reason").asString("").equals("end_turn")) {   // refusal, max_tokens...
            return null;
        }
        String text = null;
        for (JsonNode block : reply.path("content")) {
            if (block.path("type").asString("").equals("text")) {
                text = block.path("text").asString("");
            }
        }
        return text;
    }
}
