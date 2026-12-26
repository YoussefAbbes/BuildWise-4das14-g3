package com.dynamika.buildwise.workforce.service;

import com.dynamika.buildwise.workforce.dto.SafetyInspectionResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SafetyInspectionService {
    private static final Logger log = LoggerFactory.getLogger(SafetyInspectionService.class);
    private static final String FORMAT = """
            {
              "type": "object",
              "properties": {
                "people": {
                  "type": "array", "maxItems": 8,
                  "items": {
                    "type": "object",
                    "properties": {
                      "evidence": {"type": "string", "maxLength": 200},
                      "helmet": {"type": "string", "enum": ["PRESENT", "MISSING", "UNCERTAIN"]},
                      "vest": {"type": "string", "enum": ["PRESENT", "MISSING", "UNCERTAIN"]}
                    },
                    "required": ["evidence", "helmet", "vest"],
                    "additionalProperties": false
                  }
                },
                "hazards": {
                  "type": "array", "maxItems": 3,
                  "items": {
                    "type": "object",
                    "properties": {
                      "evidence": {"type": "string", "maxLength": 200},
                      "label": {"type": "string", "enum": ["Chute de hauteur", "Trébuchement au sol",
                        "Fers à béton exposés", "Matériaux instables", "Tranchée ou trou",
                        "Engin ou charge suspendue", "Risque électrique", "Autre danger"]},
                      "severity": {"type": "string", "enum": ["LOW", "MEDIUM", "HIGH"]}
                    },
                    "required": ["evidence", "label", "severity"],
                    "additionalProperties": false
                  }
                },
                "uncertainties": {"type": "array", "maxItems": 2, "items": {"type": "string", "maxLength": 200}},
                "summary": {"type": "string", "maxLength": 300}
              },
              "required": ["people", "hazards", "uncertainties", "summary"],
              "additionalProperties": false
            }
            """;
    // En anglais, sans exemple de danger : le petit modèle suit mieux, et recopiait l'exemple dans ses réponses.
    private static final String PROMPT = """
            You are checking a construction site photo for safety. Fill in the JSON.
            people: list each visible person separately, from left to right. One entry is one person, never a group. \
            Empty list if there is nobody. evidence: this person's head, then the clothes on the upper body, with colors. \
            helmet: PRESENT only if a hard hat is on the head, MISSING if you can see hair, a cap or a scarf, \
            UNCERTAIN if the head is not visible. vest: PRESENT only if a bright high-visibility vest is worn, \
            MISSING if you can see ordinary clothes, UNCERTAIN if the colors cannot be seen.
            hazards: up to three different dangers really visible in the photo. Empty list if the scene is safe. \
            evidence: the object or situation you see, and where. label: one of Chute de hauteur, Trébuchement au sol, \
            Fers à béton exposés, Matériaux instables, Tranchée ou trou, Engin ou charge suspendue, Risque électrique, \
            Autre danger. severity: HIGH if it can kill, MEDIUM if it can injure, LOW otherwise.
            uncertainties: what the photo cannot show.
            summary: one sentence about the scene.
            Never invent anything and do not identify anyone.
            IMPORTANT: write evidence, uncertainties and summary in French (français), in short sentences.
            """;
    private static final String SAFETY_NOTICE = "Analyse indicative par IA, à confirmer sur place par un responsable.";
    private static final int LONGEST_SIDE = 1024;   // au-delà, le modèle local ne voit pas mieux et met plus longtemps

    private final ObjectMapper mapper;
    private final HttpClient http;
    private final boolean enabled;
    private final String baseUrl;
    private final String model;
    private final Duration timeout;
    private final String assistantUrl;

    public SafetyInspectionService(ObjectMapper mapper,
                                   @Value("${buildwise.vision.enabled:false}") boolean enabled,
                                   @Value("${buildwise.vision.url:http://localhost:8085}") String baseUrl,
                                   @Value("${buildwise.vision.model:ggml-org/Qwen2.5-VL-3B-Instruct-GGUF}") String model,
                                   @Value("${buildwise.vision.timeout:170s}") Duration timeout,
                                   @Value("${buildwise.assistant.url:}") String assistantUrl) {
        this.mapper = mapper;
        this.enabled = enabled;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.model = model;
        this.timeout = timeout;
        this.assistantUrl = assistantUrl.replaceAll("/+$", "");
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    }

    /** Le modèle local d'abord ; éteint, trop lent ou réponse inutilisable : l'assistant, avec le jeton de l'appelant. */
    public SafetyInspectionResponse analyze(byte[] image, String mediaType, String authorization) {
        try {
            return local(image, mediaType);
        } catch (ResponseStatusException failure) {
            if (assistantUrl.isEmpty()) {
                throw failure;
            }
            log.warn("modèle de vision : {} ; l'assistant prend le relais", failure.getReason());
            return assistant(image, mediaType, authorization);
        }
    }

    private SafetyInspectionResponse assistant(byte[] image, String mediaType, String authorization) {
        try {
            var body = mapper.createObjectNode().put("type", mediaType).put("data", Base64.getEncoder().encodeToString(image));
            var request = HttpRequest.newBuilder(URI.create(assistantUrl + "/assistant/safety-inspections"))
                    .timeout(Duration.ofSeconds(50)).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)));
            if (authorization != null) {
                request.header("Authorization", authorization);
            }
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200 && mapper.readTree(response.body()) instanceof ObjectNode result) {
                return complete(result, result.path("model").asText());
            }
            log.warn("assistant : analyse de photo refusée ({})", response.statusCode());
        } catch (IOException e) {
            log.warn("assistant injoignable : {}", e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "L'analyse n'a pas abouti : ni le modèle ni l'assistant ne répondent. Vérifiez la photo vous-même.");
    }

    private SafetyInspectionResponse complete(ObjectNode result, String usedModel) throws IOException {
        result.put("model", usedModel);
        result.put("manualReviewRequired", true);
        result.put("safetyNotice", SAFETY_NOTICE);
        return mapper.treeToValue(result, SafetyInspectionResponse.class);
    }

    private SafetyInspectionResponse local(byte[] image, String mediaType) {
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
            dropEmptyHazards(result);
            return complete((ObjectNode) result, model);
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

        root.put("max_tokens", 600);

        // l'image avant le texte, sans message système : le modèle répond nettement mieux ainsi
        var content = root.putArray("messages").addObject().put("role", "user").putArray("content");
        byte[] small = shrink(image);
        String type = small == image ? mediaType : MediaType.IMAGE_JPEG_VALUE;
        content.addObject().put("type", "image_url").putObject("image_url")
                .put("url", "data:" + type + ";base64," + Base64.getEncoder().encodeToString(small));
        content.addObject().put("type", "text").put("text", PROMPT);
        return root;
    }

    /** Le petit modèle remplit parfois la liste : dangers répétés, ou dont la preuve n'est que le nom du danger. */
    private static void dropEmptyHazards(JsonNode result) {
        Set<String> seen = new HashSet<>();
        for (Iterator<JsonNode> all = result.path("hazards").elements(); all.hasNext(); ) {
            JsonNode hazard = all.next();
            String label = hazard.path("label").asText();
            if (label.equalsIgnoreCase(hazard.path("evidence").asText().trim()) || !seen.add(label)) {
                all.remove();
            }
        }
    }

    /** Réduite si elle est grande, jamais agrandie. */
    private static byte[] shrink(byte[] image) throws IOException {
        BufferedImage full = ImageIO.read(new ByteArrayInputStream(image));
        if (full == null || Math.max(full.getWidth(), full.getHeight()) <= LONGEST_SIDE) {
            return image;
        }
        double scale = (double) LONGEST_SIDE / Math.max(full.getWidth(), full.getHeight());
        int width = Math.max(1, (int) Math.round(full.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(full.getHeight() * scale));
        BufferedImage small = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D pen = small.createGraphics();
        pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        pen.drawImage(full, 0, 0, width, height, null);
        pen.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(small, "jpg", out);
        return out.toByteArray();
    }

    private ResponseStatusException unavailable(Exception cause) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Le service de vision est injoignable. Vérifiez que son conteneur fonctionne.", cause);
    }
}
