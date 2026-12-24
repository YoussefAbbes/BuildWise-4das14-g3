package com.dynamika.buildwise.identity.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;

/**
 * Le travail facultatif, fait après la réponse : un serveur d'e-mail ou RabbitMQ lent ne fait attendre personne, et le
 * temps de réponse ne dit pas ce qui a été trouvé.
 * ponytail: en mémoire ; un travail en attente est perdu si le service s'arrête (la personne redemande).
 */
@Component
public class Background {
    private static final Logger log = LoggerFactory.getLogger(Background.class);

    private final TaskExecutor executor;

    // le pool de Spring Boot, réglé par spring.task.execution.pool.*
    public Background(TaskExecutor applicationTaskExecutor) {
        this.executor = applicationTaskExecutor;
    }

    /** Un échec, ou une file pleine, ne donne qu'une ligne de log : le type de l'erreur, son texte peut citer quelqu'un. */
    public void run(String what, Runnable task) {
        try {
            executor.execute(() -> {
                try {
                    task.run();
                } catch (RuntimeException e) {
                    log.warn("{} : échec ({})", what, e.getClass().getSimpleName());
                }
            });
        } catch (TaskRejectedException e) {
            log.warn("{} : abandonné, trop de travaux en attente", what);
        }
    }
}
