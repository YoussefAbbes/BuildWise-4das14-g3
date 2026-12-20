package com.dynamika.buildwise.workforce.client;

import com.dynamika.buildwise.workforce.exception.NotFoundException;
import com.dynamika.buildwise.workforce.exception.UpstreamException;
import feign.FeignException;
import feign.codec.DecodeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.http.HttpStatus;

public class PlanningFallbackFactory implements FallbackFactory<PlanningClient> {
    private static final Logger log = LoggerFactory.getLogger(PlanningFallbackFactory.class);

    @Override
    public PlanningClient create(Throwable cause) {
        return id -> {
            if (cause instanceof DecodeException) {
                log.warn("réponse illisible de planning pour la tâche {} : {}", id, cause.toString());
                throw new UpstreamException(HttpStatus.BAD_GATEWAY, "réponse illisible de planning");
            }
            if (cause instanceof FeignException.NotFound) {
                throw new NotFoundException("tâche inconnue : " + id);
            }
            if (cause instanceof FeignException.Unauthorized) {
                throw new UpstreamException(HttpStatus.UNAUTHORIZED,
                        "planning refuse l'appel : jeton absent ou invalide");
            }
            if (cause instanceof FeignException.Forbidden) {
                throw new UpstreamException(HttpStatus.FORBIDDEN, "planning refuse l'appel : accès interdit");
            }
            log.warn("planning indisponible pour la tâche {} : {}", id, cause.toString());
            throw new UpstreamException(HttpStatus.SERVICE_UNAVAILABLE, "planning indisponible");
        };
    }
}
