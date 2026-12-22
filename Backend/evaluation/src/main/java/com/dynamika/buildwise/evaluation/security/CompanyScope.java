package com.dynamika.buildwise.evaluation.security;

import com.dynamika.buildwise.evaluation.client.WorkforceClient;
import com.dynamika.buildwise.evaluation.dto.WorkerDto;
import com.dynamika.buildwise.evaluation.exception.NotFoundException;
import com.dynamika.buildwise.evaluation.exception.UpstreamException;
import com.dynamika.buildwise.evaluation.service.KnownWorkerService;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * À quelle entreprise l'appelant est-il limité ? Lu dans son jeton Keycloak (claim companyId).
 * Aucune limite : sécurité éteinte, événement RabbitMQ (pas de jeton), rôle ADMIN, jeton sans companyId.
 */
@Component
public class CompanyScope {
    private static final Logger log = LoggerFactory.getLogger(CompanyScope.class);

    private final WorkforceClient workforce;
    private final KnownWorkerService known;

    public CompanyScope(WorkforceClient workforce, KnownWorkerService known) {
        this.workforce = workforce;
        this.known = known;
    }

    /** L'entreprise de l'appelant ; null : aucune limite. */
    public UUID companyId() {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken caller)) {
            return null;
        }
        Jwt token = caller.getToken();
        String companyId = token.getClaimAsString("companyId");
        if (companyId == null || isAdmin(token)) {
            return null;
        }
        try {
            return UUID.fromString(companyId);
        } catch (IllegalArgumentException e) {
            // un companyId illisible ne doit jamais ouvrir l'accès à tout : 403
            throw new AccessDeniedException("companyId illisible dans le jeton");
        }
    }

    /**
     * L'appelant peut-il voir cet ouvrier ? L'entreprise de l'ouvrier vient de workforce ; workforce éteint : de la
     * copie locale. Ouvrier inconnu des deux : 503, jamais "oui".
     */
    public boolean seesWorker(UUID workerId) {
        UUID mine = companyId();
        if (mine == null) {
            return true;   // aucun appel à workforce
        }
        try {
            return askWorkforce(workerId, mine);
        } catch (UpstreamException e) {
            return fromCopy(workerId, mine, e);
        }
    }

    /**
     * Les lignes dont l'appelant peut voir l'ouvrier. workforce éteint : il n'est demandé qu'une fois, puis la copie
     * locale décide ; les ouvriers inconnus sont laissés de côté. 503 seulement s'il ne reste rien à montrer.
     */
    public <T> List<T> visible(List<T> rows, Function<T, UUID> workerOf) {
        UUID mine = companyId();
        if (mine == null) {
            return rows;
        }
        Map<UUID, Boolean> seen = new HashMap<>();
        UpstreamException down = null;
        boolean unknown = false;
        for (UUID workerId : rows.stream().map(workerOf).distinct().toList()) {
            if (down == null) {
                try {
                    seen.put(workerId, askWorkforce(workerId, mine));
                    continue;
                } catch (UpstreamException e) {
                    if (e.status() != HttpStatus.SERVICE_UNAVAILABLE) {
                        throw e;
                    }
                    down = e;
                }
            }
            try {
                seen.put(workerId, fromCopy(workerId, mine, down));
            } catch (UpstreamException e) {
                unknown = true;
                seen.put(workerId, false);
            }
        }
        List<T> kept = rows.stream().filter(row -> seen.get(workerOf.apply(row))).toList();
        if (unknown) {
            if (kept.isEmpty()) {
                throw down;
            }
            log.warn("workforce indisponible : liste incomplète, des ouvriers n'ont pas de copie locale");
        }
        return kept;
    }

    /** Avant une écriture : workforce doit répondre, la copie locale ne suffit pas. 404 pour une autre entreprise. */
    public void requireWorker(UUID workerId) {
        if (!mayWriteOn(workerId)) {
            throw new NotFoundException("ouvrier inconnu : " + workerId);
        }
    }

    /** Comme seesWorker, sans la copie locale : elle peut être périmée. workforce éteint : 503. */
    public boolean mayWriteOn(UUID workerId) {
        UUID mine = companyId();
        return mine == null || askWorkforce(workerId, mine);
    }

    // L'entreprise est comparée ici aussi : un workforce qui ne contrôle pas le jeton répond pour toutes les entreprises.
    private boolean askWorkforce(UUID workerId, UUID mine) {
        try {
            WorkerDto worker = workforce.worker(workerId);
            known.remember(workerId, worker.fullName(), worker.companyId());
            return mine.equals(worker.companyId());
        } catch (NotFoundException e) {
            known.forget(workerId, mine);
            return false;
        }
    }

    // Seulement pour une panne (503) : un refus de workforce (401, 403) reste un refus.
    private boolean fromCopy(UUID workerId, UUID mine, UpstreamException cause) {
        if (cause.status() != HttpStatus.SERVICE_UNAVAILABLE) {
            throw cause;
        }
        return known.companyOf(workerId).map(mine::equals).orElseThrow(() -> cause);
    }

    private static boolean isAdmin(Jwt token) {
        Map<String, Object> realm = token.getClaimAsMap("realm_access");
        return realm != null && realm.get("roles") instanceof Collection<?> roles && roles.contains("ADMIN");
    }
}
