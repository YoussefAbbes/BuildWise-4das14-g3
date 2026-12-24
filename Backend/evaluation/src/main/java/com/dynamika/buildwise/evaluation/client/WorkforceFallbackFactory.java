package com.dynamika.buildwise.evaluation.client;

import com.dynamika.buildwise.evaluation.exception.NotFoundException;
import com.dynamika.buildwise.evaluation.exception.UpstreamException;
import feign.FeignException;
import feign.codec.DecodeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

// Traduit l'échec de l'appel à workforce en réponse HTTP d'evaluation (format de GlobalExceptionHandler).
@Component
public class WorkforceFallbackFactory implements FallbackFactory<WorkforceClient> {
    private static final Logger log = LoggerFactory.getLogger(WorkforceFallbackFactory.class);

    @Override
    public WorkforceClient create(Throwable cause) {
        return id -> {
            // DecodeException est une FeignException : à tester avant les autres
            if (cause instanceof DecodeException) {
                log.warn("réponse illisible de workforce pour l'ouvrier {} : {}", id, cause.toString());
                throw new UpstreamException(HttpStatus.BAD_GATEWAY, "réponse illisible de workforce");
            }
            if (cause instanceof FeignException.NotFound) {
                throw new NotFoundException("ouvrier inconnu : " + id);
            }
            if (cause instanceof FeignException.Unauthorized) {
                throw new UpstreamException(HttpStatus.UNAUTHORIZED, "workforce refuse l'appel : jeton absent ou invalide");
            }
            if (cause instanceof FeignException.Forbidden) {
                throw new UpstreamException(HttpStatus.FORBIDDEN, "workforce refuse l'appel : accès interdit");
            }
            // la vraie raison du 503 (délai dépassé, disjoncteur ouvert, workforce injoignable...) reste dans le log
            log.warn("workforce indisponible pour l'ouvrier {} : {}", id, cause.toString());
            throw new UpstreamException(HttpStatus.SERVICE_UNAVAILABLE, "workforce indisponible");
        };
    }
}
