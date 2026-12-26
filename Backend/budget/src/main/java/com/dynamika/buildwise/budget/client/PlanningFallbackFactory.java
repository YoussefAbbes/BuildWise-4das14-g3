
package com.dynamika.buildwise.budget.client;

import com.dynamika.buildwise.budget.dto.PlanningProgress;
import com.dynamika.buildwise.budget.dto.PlanningProject;
import com.dynamika.buildwise.budget.exception.NotFoundException;
import com.dynamika.buildwise.budget.exception.UpstreamException;

import feign.FeignException;
import feign.codec.DecodeException;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        name = "buildwise.sync.enabled",
        havingValue = "true"
)
public class PlanningFallbackFactory implements FallbackFactory<PlanningClient> {

    private static final Logger log =
            LoggerFactory.getLogger(PlanningFallbackFactory.class);

    @Override
    public PlanningClient create(Throwable cause) {

        return new PlanningClient() {

            @Override
            public PlanningProgress progress(UUID id) {
                throw handleFailure(cause, "chantier", id);
            }

            @Override
            public List<PlanningProject> projects(UUID companyId) {
                throw handleFailure(cause, "entreprise", companyId);
            }
        };
    }

    /**
     * Traduit les erreurs provenant du service Planning :
     * 404 -> ressource introuvable
     * 401 -> jeton absent ou invalide
     * 403 -> accès interdit
     * 502 -> réponse illisible
     * 503 -> Planning indisponible
     */
    private RuntimeException handleFailure(
            Throwable cause,
            String resource,
            UUID id) {

        if (cause instanceof FeignException.NotFound) {
            return new NotFoundException(
                    resource + " introuvable : " + id
            );
        }

        if (cause instanceof FeignException.Unauthorized) {
            return new UpstreamException(
                    HttpStatus.UNAUTHORIZED,
                    "planning refuse l'appel : jeton absent ou invalide"
            );
        }

        if (cause instanceof FeignException.Forbidden) {
            return new UpstreamException(
                    HttpStatus.FORBIDDEN,
                    "planning refuse l'appel : accès interdit"
            );
        }

        if (cause instanceof DecodeException) {
            log.warn(
                    "Réponse illisible de planning pour {} {} : {}",
                    resource,
                    id,
                    cause.toString()
            );

            return new UpstreamException(
                    HttpStatus.BAD_GATEWAY,
                    "réponse de planning illisible"
            );
        }

        log.warn(
                "Planning indisponible pour {} {} : {}",
                resource,
                id,
                cause.toString()
        );

        return new UpstreamException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "planning indisponible"
        );
    }
}
