package com.dynamika.buildwise.evaluation.controller;

import com.dynamika.buildwise.evaluation.dto.ReviewAnalysisRequest;
import com.dynamika.buildwise.evaluation.exception.UpstreamException;
import com.dynamika.buildwise.evaluation.service.ReviewAnalyst;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * L'IA peut dépasser les 10 s que la Gateway laisse à une réponse pour commencer. Celle-ci commence donc tout de
 * suite (SSE), avec un signe de vie pendant l'attente, puis "draft" (la proposition) ou "failed" (la raison).
 */
@RestController
@RequestMapping("/reviews")
@Tag(name = "Review analysis", description = "Proposer un avis à partir d'une phrase")
public class ReviewAnalysisController {
    private static final Logger log = LoggerFactory.getLogger(ReviewAnalysisController.class);

    private final ReviewAnalyst analyst;
    // Deux fils par analyse (l'attente et l'appel), libérés après usage.
    private final ExecutorService threads = Executors.newCachedThreadPool();

    public ReviewAnalysisController(ReviewAnalyst analyst) {
        this.analyst = analyst;
    }

    @PostMapping(path = "/analyse", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Proposer un avis à partir d'une phrase",
            description = "N'enregistre rien. 503 si la clé de l'IA manque. Le résultat arrive dans l'événement draft,"
                    + " un échec dans l'événement failed.")
    public SseEmitter analyse(@Valid @RequestBody ReviewAnalysisRequest request, HttpServletResponse response) {
        analyst.requireReady();
        response.setHeader("X-Accel-Buffering", "no");
        SseEmitter emitter = new SseEmitter(90_000L);
        threads.execute(() -> follow(emitter, threads.submit(() -> analyst.analyse(request))));
        return emitter;
    }

    private static void follow(SseEmitter emitter, Future<?> draft) {
        try {
            while (true) {
                emitter.send(SseEmitter.event().comment("analyse"));
                try {
                    emitter.send(SseEmitter.event().name("draft").data(draft.get(3, TimeUnit.SECONDS)));
                    break;
                } catch (TimeoutException e) {
                    // pas encore : un nouveau signe de vie
                }
            }
            emitter.complete();
        } catch (ExecutionException e) {
            fail(emitter, e.getCause());
        } catch (IOException | InterruptedException | RuntimeException e) {
            draft.cancel(true);   // l'écran est parti
            emitter.complete();
        }
    }

    private static void fail(SseEmitter emitter, Throwable cause) {
        boolean known = cause instanceof UpstreamException;
        if (!known) {
            log.error("analyse IA en échec", cause);
        }
        try {
            emitter.send(SseEmitter.event().name("failed")
                    .data(Map.of("detail", known ? cause.getMessage() : "l'analyse a échoué : réessayez")));
        } catch (IOException | RuntimeException e) {
            log.debug("écran parti avant la réponse : {}", e.toString());
        }
        emitter.complete();
    }

    @PreDestroy
    void stop() {
        threads.shutdownNow();
    }
}
