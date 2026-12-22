package com.dynamika.buildwise.evaluation.client;

import com.dynamika.buildwise.evaluation.exception.UpstreamException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Appelle l'API Claude (Anthropic) et rend un JSON conforme au schéma demandé.
 * La clé vient de la variable d'environnement ANTHROPIC_API_KEY : jamais dans application.properties ni dans Git.
 * Sans clé, le reste du service fonctionne ; seule l'analyse répond 503.
 */
@Component
public class ClaudeClient {
    private static final Logger log = LoggerFactory.getLogger(ClaudeClient.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final RestClient http;
    private final String key;
    private final String model;

    // Valeurs par défaut ici : application.properties n'a pas à changer.
    public ClaudeClient(@Value("${ANTHROPIC_API_KEY:}") String key,
                        @Value("${buildwise.ai.model:claude-opus-5-6}") String model,
                        @Value("${buildwise.ai.url:https://api.anthropic.com}") String url) {
        this.key = key.trim();
        this.model = model;
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        requests.setReadTimeout(Duration.ofSeconds(60));
        this.http = RestClient.builder().baseUrl(url).requestFactory(requests).build();
    }

    /** UpstreamException 503 sans clé : à appeler avant de commencer une réponse. */
    public void requireKey() {
        if (key.isEmpty()) {
            throw new UpstreamException(HttpStatus.SERVICE_UNAVAILABLE,
                    "analyse par IA non configurée : la clé ANTHROPIC_API_KEY manque sur le serveur");
        }
    }

    public JsonNode ask(String instructions, String message, Map<String, Object> schema) {
        requireKey();
        JsonNode reply = send(Map.of(
                "model", model,
                "max_tokens", 4000,   // réflexion comprise
                "system", instructions,
                "messages", List.of(Map.of("role", "user", "content", message)),
                "output_config", Map.of("effort", "low", "format", Map.of("type", "json_schema", "schema", schema)),
                // une demande refusée à tort par un filtre est rejouée sur un autre modèle, dans le même appel
                "fallbacks", "default"));
        String stop = reply == null ? "" : reply.path("stop_reason").asString("");
        if (!stop.equals("end_turn")) {   // refusal, max_tokens, schema_enforcement_failed : contenu inutilisable
            log.warn("analyse IA inutilisable, stop_reason={}", stop);
            throw new UpstreamException(HttpStatus.BAD_GATEWAY,
                    "l'IA n'a pas pu analyser cette phrase : reformulez-la, ou remplissez le formulaire");
        }
        String text = null;
        for (JsonNode block : reply.path("content")) {
            if (block.path("type").asString("").equals("text")) {
                text = block.path("text").asString("");
            }
        }
        try {
            return JSON.readTree(text == null ? "" : text);
        } catch (JacksonException e) {
            throw new UpstreamException(HttpStatus.BAD_GATEWAY, "réponse de l'IA illisible : réessayez");
        }
    }

    private JsonNode send(Map<String, Object> body) {
        try {
            return http.post().uri("/v1/messages")
                    .header("x-api-key", key)
                    .header("anthropic-version", "2026-10-21")
                    .header("anthropic-beta", "server-side-fallback-2026-07-01")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            log.warn("API Claude : {} {}", status, e.getResponseBodyAsString());
            if (status == 401 || status == 403) {
                throw new UpstreamException(HttpStatus.BAD_GATEWAY, "la clé de l'IA est refusée : vérifiez ANTHROPIC_API_KEY");
            }
            if (status == 429 || status >= 500) {
                throw new UpstreamException(HttpStatus.SERVICE_UNAVAILABLE, "l'IA est très demandée : réessayez dans un instant");
            }
            throw new UpstreamException(HttpStatus.BAD_GATEWAY, "l'IA a refusé la demande (" + status + ")");
        } catch (RestClientException e) {
            log.warn("API Claude injoignable : {}", e.toString());
            throw new UpstreamException(HttpStatus.SERVICE_UNAVAILABLE, "l'IA ne répond pas : réessayez dans un instant");
        }
    }
}
