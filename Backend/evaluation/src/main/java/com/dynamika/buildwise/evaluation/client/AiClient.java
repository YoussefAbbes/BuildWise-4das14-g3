package com.dynamika.buildwise.evaluation.client;

import com.dynamika.buildwise.evaluation.exception.UpstreamException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Une IA qui rend un JSON conforme au schéma demandé. Ici : l'envoi, les erreurs, la lecture. Chaque fournisseur
 * (GroqClient, ClaudeClient) dit seulement comment la demande s'écrit et où se trouve la réponse.
 * La clé vient d'une variable d'environnement : jamais dans application.properties ni dans Git.
 */
public abstract class AiClient {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Logger log = LoggerFactory.getLogger(getClass());
    private final RestClient http;
    private final String key;
    private final String keyName;
    private final String path;

    protected AiClient(String keyName, String key, String url, String path) {
        this.keyName = keyName;
        this.key = key.trim();
        this.path = path;
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        requests.setReadTimeout(Duration.ofSeconds(60));
        this.http = RestClient.builder().baseUrl(url).requestFactory(requests).build();
    }

    protected abstract Consumer<HttpHeaders> headers(String key);

    protected abstract Map<String, Object> body(String instructions, String message, Map<String, Object> schema);

    /** Le texte de la réponse ; null si elle est inutilisable (refusée, coupée). */
    protected abstract String textOf(JsonNode reply);

    public boolean hasKey() {
        return !key.isEmpty();
    }

    public JsonNode ask(String instructions, String message, Map<String, Object> schema) {
        JsonNode reply = send(body(instructions, message, schema));
        String text = reply == null ? null : textOf(reply);
        if (text == null) {
            log.warn("analyse IA inutilisable : réponse refusée, coupée ou vide");
            throw new UpstreamException(HttpStatus.BAD_GATEWAY,
                    "l'IA n'a pas pu analyser cette phrase : reformulez-la, ou remplissez le formulaire");
        }
        try {
            return JSON.readTree(text);
        } catch (JacksonException e) {
            throw new UpstreamException(HttpStatus.BAD_GATEWAY, "réponse de l'IA illisible : réessayez");
        }
    }

    // Le code seulement : le reste de la réponse peut reprendre la phrase ou l'avis d'un ouvrier.
    static String errorCode(String body) {
        try {
            JsonNode error = JSON.readTree(body).path("error");
            String code = error.path("code").asString("");
            if (code.isEmpty()) {
                code = error.path("type").asString("");
            }
            return code.matches("[a-z0-9_]{1,60}") ? code : "sans code";
        } catch (JacksonException e) {
            return "sans code";
        }
    }

    private JsonNode send(Map<String, Object> body) {
        try {
            return http.post().uri(path).headers(headers(key)).contentType(MediaType.APPLICATION_JSON)
                    .body(body).retrieve().body(JsonNode.class);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            log.warn("IA : {} {}", status, errorCode(e.getResponseBodyAsString()));
            if (status == 401 || status == 403) {
                throw new UpstreamException(HttpStatus.BAD_GATEWAY, "la clé de l'IA est refusée : vérifiez " + keyName);
            }
            if (status == 429) {
                throw new UpstreamException(HttpStatus.SERVICE_UNAVAILABLE,
                        "limite d'utilisation de l'IA atteinte : réessayez plus tard, ou remplissez le formulaire");
            }
            if (status >= 500) {
                throw new UpstreamException(HttpStatus.SERVICE_UNAVAILABLE,
                        "l'IA est très demandée : réessayez dans un instant");
            }
            throw new UpstreamException(HttpStatus.BAD_GATEWAY, "l'IA a refusé la demande (" + status + ")");
        } catch (RestClientException e) {
            log.warn("IA injoignable : {}", e.toString());
            throw new UpstreamException(HttpStatus.SERVICE_UNAVAILABLE, "l'IA ne répond pas : réessayez dans un instant");
        }
    }
}
