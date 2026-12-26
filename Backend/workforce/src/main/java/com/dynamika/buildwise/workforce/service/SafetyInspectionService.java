package com.dynamika.buildwise.workforce.service;

import com.dynamika.buildwise.workforce.dto.SafetyInspectionResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SafetyInspectionService {
    private static final String FORMAT = """
            {
              "type": "object",
              "properties": {
                "summary": {"type": "string"},
                "people": {
                  "type": "array",
                  "items": {
                    "type": "object",
                    "properties": {
                      "helmet": {"type": "string", "enum": ["PRESENT", "MISSING", "UNCERTAIN"]},
                      "vest": {"type": "string", "enum": ["PRESENT", "MISSING", "UNCERTAIN"]},
                      "evidence": {"type": "string"}
                    },
                    "required": ["helmet", "vest", "evidence"],
                    "additionalProperties": false
                  }
                },
                "hazards": {
                  "type": "array",
                  "items": {
                    "type": "object",
                    "properties": {
                      "label": {"type": "string"},
                      "severity": {"type": "string", "enum": ["LOW", "MEDIUM", "HIGH"]},
                      "evidence": {"type": "string"}
                    },
                    "required": ["label", "severity", "evidence"],
                    "additionalProperties": false
                  }
                },
                "uncertainties": {"type": "array", "items": {"type": "string"}}
              },
              "required": ["summary", "people", "hazards", "uncertainties"],
              "additionalProperties": false
            }
            """;
    private static final String PROMPT = """
            Analyse uniquement les éléments de sécurité clairement visibles sur cette photo de chantier.
            Réponds en français exclusivement, selon le schéma JSON fourni.
            Toutes les valeurs textuelles de summary, evidence, label et uncertainties doivent être en français,
            même si le nom d'un équipement est habituellement en anglais. N'insère aucun texte anglais.
            Pour chaque personne entièrement ou partiellement visible, indique si un casque et un gilet
            de haute visibilité sont clairement présents, clairement absents, ou incertains.
            Ne déduis jamais une absence d'EPI si la zone concernée est cachée, trop petite, floue ou hors cadre :
            utilise UNCERTAIN et explique la limite. Ne compte pas les personnes non visibles.
            Signale les dangers réellement visibles (par exemple un câble au sol ou un risque de chute), avec une justification visuelle concise.
            Un cône ou une barrière correctement placé est une mesure de protection, pas un danger en soi.
            Ne qualifie pas un danger de faible uniquement parce qu'un objet est présent : évalue le risque visible,
            et utilise UNCERTAIN dans le texte quand le contexte ne permet pas de trancher.
            Si la photo ne permet pas une observation fiable, laisse les listes vides et explique pourquoi
            dans uncertainties. N'identifie personne, ne décris aucun visage, ne reconnais aucune identité,
            et ne recommande ni sanction ni décision automatique.
            """;
    private static final String SYSTEM_PROMPT = """
            Tu es un assistant d'aide à la vérification de sécurité sur chantier.
            Retourne uniquement les données conformes au schéma JSON. Écris toutes les phrases et tous les libellés
            exclusivement en français ; seuls les codes imposés par les énumérations peuvent rester en anglais.
            Décris uniquement ce qui est visible. Les dispositifs de balisage correctement placés ne sont pas eux-mêmes
            des dangers. Sois prudent et explicite sur les incertitudes ; un humain doit toujours vérifier le résultat.
            """;
    private static final String SAFETY_NOTICE =
            "Analyse indicative par modèle visuel local. À confirmer sur place par un responsable ; "
                    + "ne remplace pas les règles de sécurité ni une inspection humaine.";

    private final ObjectMapper mapper;
    private final HttpClient http;
    private final boolean enabled;
    private final String baseUrl;
    private final String model;
    private final Duration timeout;

    public SafetyInspectionService(ObjectMapper mapper,
                                   @Value("${buildwise.vision.enabled:false}") boolean enabled,
                                   @Value("${buildwise.vision.url:http://localhost:8085}") String baseUrl,
                                   @Value("${buildwise.vision.model:ggml-org/Qwen2.5-VL-3B-Instruct-GGUF}") String model,
                                   @Value("${buildwise.vision.timeout:170s}") Duration timeout) {
        this.mapper = mapper;
        this.enabled = enabled;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.model = model;
        this.timeout = timeout;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    }

    public SafetyInspectionResponse analyze(byte[] image, String mediaType) {
        if (!enabled) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "L'analyse visuelle est désactivée. Activez BUILDWISE_VISION_ENABLED et démarrez le service de vision.");
        }
        try {
            JsonNode requestBody = request(image, mediaType);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/v1/chat/completions"))
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(requestBody)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 503) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Le modèle de vision est encore en cours de chargement. Réessayez dans quelques instants.");
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "Le service de vision n'a pas pu analyser cette image.");
            }
            JsonNode content = mapper.readTree(response.body()).path("choices").path(0).path("message").path("content");
            if (!content.isTextual() || content.asText().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "Le modèle de vision a renvoyé une réponse vide.");
            }
            JsonNode result = mapper.readTree(content.asText());
            if (!result.isObject()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "Le modèle de vision a renvoyé un résultat invalide.");
            }
            var responseBody = (com.fasterxml.jackson.databind.node.ObjectNode) result;
            responseBody.put("model", model);
            responseBody.put("manualReviewRequired", true);
            responseBody.put("safetyNotice", SAFETY_NOTICE);
            return mapper.treeToValue(result, SafetyInspectionResponse.class);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (java.net.http.HttpTimeoutException e) {
            throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT,
                    "L'analyse dépasse le délai autorisé. Réessayez avec une image plus petite.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "L'analyse visuelle a été interrompue.", e);
        } catch (ConnectException e) {
            throw unavailable(e);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Réponse invalide du service de vision.", e);
        }
    }

    private JsonNode request(byte[] image, String mediaType) throws IOException {
        var root = mapper.createObjectNode();
        root.put("model", model);
        root.put("stream", false);
        root.put("temperature", 0);
        var jsonSchema = mapper.createObjectNode();
        jsonSchema.put("name", "inspection");
        jsonSchema.set("schema", mapper.readTree(FORMAT));
        var responseFormat = mapper.createObjectNode();
        responseFormat.put("type", "json_schema");
        responseFormat.set("json_schema", jsonSchema);
        root.set("response_format", responseFormat);

        var messages = root.putArray("messages");
        messages.addObject().put("role", "system").put("content", SYSTEM_PROMPT);
        var message = messages.addObject();
        message.put("role", "user");
        var content = message.putArray("content");
        content.addObject().put("type", "text").put("text", PROMPT);
        String imageType = MediaType.IMAGE_PNG_VALUE.equals(mediaType)
                ? MediaType.IMAGE_PNG_VALUE : MediaType.IMAGE_JPEG_VALUE;
        String imageDataUrl = "data:" + imageType + ";base64," + Base64.getEncoder().encodeToString(image);
        content.addObject().put("type", "image_url").putObject("image_url").put("url", imageDataUrl);
        return root;
    }

    private ResponseStatusException unavailable(Exception cause) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Le service de vision est injoignable. Vérifiez que son conteneur fonctionne.", cause);
    }
}
