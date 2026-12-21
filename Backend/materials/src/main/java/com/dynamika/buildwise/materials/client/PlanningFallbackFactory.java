package com.dynamika.buildwise.materials.client;

import com.dynamika.buildwise.materials.exception.NotFoundException;
import com.dynamika.buildwise.materials.exception.UpstreamException;
import feign.FeignException;
import feign.codec.DecodeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Traduit l'échec de l'appel à planning en exceptions du service (mises en forme par GlobalExceptionHandler) :
 * 404 -> 404, 401 / 403 -> transmis, réponse illisible -> 502, tout le reste -> 503
 * (injoignable, trop lent, 5xx, disjoncteur ouvert).
 */
@Component
@ConditionalOnProperty(name = "buildwise.sync.enabled", havingValue = "true")
public class PlanningFallbackFactory implements FallbackFactory<PlanningClient> {
    private static final Logger log = LoggerFactory.getLogger(PlanningFallbackFactory.class);

    @Override
    public PlanningClient create(Throwable cause) {
        return id -> {
            if (cause instanceof FeignException.NotFound) {
                throw new NotFoundException("chantier introuvable : " + id);
            }
            if (cause instanceof FeignException.Unauthorized) {
                throw new UpstreamException(HttpStatus.UNAUTHORIZED, "planning refuse l'appel : jeton absent ou invalide");
            }
            if (cause instanceof FeignException.Forbidden) {
                throw new UpstreamException(HttpStatus.FORBIDDEN, "planning refuse l'appel : accès interdit");
            }
            if (cause instanceof DecodeException) {
                log.warn("réponse illisible de planning pour le chantier {} : {}", id, cause.toString());
                throw new UpstreamException(HttpStatus.BAD_GATEWAY, "réponse de planning illisible");
            }
            // la vraie raison du 503 (délai dépassé, disjoncteur ouvert, planning injoignable, 5xx...) reste dans le log
            log.warn("planning indisponible pour le chantier {} : {}", id, cause.toString());
            throw new UpstreamException(HttpStatus.SERVICE_UNAVAILABLE, "planning indisponible");
        };
    }
}
