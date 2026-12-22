package com.dynamika.buildwise.evaluation.service;

import com.dynamika.buildwise.evaluation.events.BuildwiseEvent;
import com.dynamika.buildwise.evaluation.events.LiveSignal;
import com.dynamika.buildwise.evaluation.events.ReviewCriteriaSaved;
import com.dynamika.buildwise.evaluation.events.SafetyAlert;
import com.dynamika.buildwise.evaluation.events.WorkerRated;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Les écrans ouverts sur cette instance (GET /reviews/stream). Un signal dit seulement "cet ouvrier a changé" :
 * l'écran relit ensuite ses données par les routes habituelles, avec leurs contrôles.
 * Les avis de l'autre instance arrivent par events/LiveEventListener.
 */
@Service
public class LiveUpdates {
    private static final Logger log = LoggerFactory.getLogger(LiveUpdates.class);
    // sous les 10 s de silence que la Gateway tolère (response-timeout)
    private static final Duration HEARTBEAT = Duration.ofSeconds(5);

    /** companyId null : aucune limite, comme dans CompanyScope. */
    private record Screen(UUID companyId, SseEmitter emitter) {}

    private final Set<Screen> screens = ConcurrentHashMap.newKeySet();
    private final KnownWorkerService known;
    // ponytail: un seul fil envoie à tous les écrans ; un par écran si un réseau lent finit par retarder les autres.
    private final ScheduledExecutorService sender = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "live-updates");
        thread.setDaemon(true);
        return thread;
    });

    public LiveUpdates(KnownWorkerService known) {
        this.known = known;
        sender.scheduleWithFixedDelay(() -> screens.forEach(s -> send(s, SseEmitter.event().comment("ok"))),
                HEARTBEAT.toMillis(), HEARTBEAT.toMillis(), TimeUnit.MILLISECONDS);
    }

    public SseEmitter open(UUID companyId, Duration life) {
        SseEmitter emitter = new SseEmitter(life.toMillis());
        Screen screen = new Screen(companyId, emitter);
        emitter.onCompletion(() -> screens.remove(screen));
        emitter.onTimeout(emitter::complete);   // fin normale : l'écran se rebranche avec un jeton neuf
        emitter.onError(e -> screens.remove(screen));
        screens.add(screen);
        // tout de suite : la Gateway attend le début de la réponse 10 s au plus
        sender.execute(() -> send(screen, SseEmitter.event().name("ready").data("{}")));
        return emitter;
    }

    // Sans RabbitMQ : les écrans de cette instance sont prévenus même quand il est éteint.
    @EventListener
    public void onEvent(BuildwiseEvent event) {
        if (event instanceof WorkerRated e) {
            push(e.eventName(), new LiveSignal(e.workerId(), null));
        } else if (event instanceof ReviewCriteriaSaved e) {
            push(e.eventName(), new LiveSignal(e.workerId(), null));
        } else if (event instanceof SafetyAlert e) {
            push(e.eventName(), new LiveSignal(e.workerId(), e.mark()));
        }
    }

    /** Ne lève rien et n'attend pas : l'avis est déjà enregistré. */
    public void push(String eventName, LiveSignal signal) {
        sender.execute(() -> {
            try {
                // entreprise inconnue : seulement les écrans sans limite
                UUID company = known.companyOf(signal.workerId()).orElse(null);
                screens.stream().filter(s -> s.companyId() == null || s.companyId().equals(company))
                        .forEach(s -> send(s, SseEmitter.event().name(eventName).data(signal)));
            } catch (RuntimeException e) {
                log.warn("écrans non prévenus de {} : {}", eventName, e.toString());
            }
        });
    }

    private void send(Screen screen, SseEmitter.SseEventBuilder event) {
        try {
            screen.emitter().send(event);
        } catch (IOException | RuntimeException e) {
            screens.remove(screen);   // onglet fermé : le navigateur ne prévient pas, l'envoi échoue
        }
    }

    // Avant l'arrêt de Tomcat : il attendrait 30 s la fin des réponses encore ouvertes.
    @EventListener(ContextClosedEvent.class)
    public void closeAll() {
        screens.forEach(s -> s.emitter().complete());
    }

    @PreDestroy
    void stop() {
        sender.shutdownNow();
    }
}
