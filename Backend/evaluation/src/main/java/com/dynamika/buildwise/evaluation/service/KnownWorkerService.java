package com.dynamika.buildwise.evaluation.service;

import com.dynamika.buildwise.evaluation.model.KnownWorker;
import com.dynamika.buildwise.evaluation.repository.KnownWorkerRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Les ouvriers déjà vus : remplis par les réponses de workforce et par l'événement WorkerUpserted. */
@Service
public class KnownWorkerService {
    private final KnownWorkerRepository workers;

    public KnownWorkerService(KnownWorkerRepository workers) {
        this.workers = workers;
    }

    /** Sans entreprise, rien n'est retenu : un ouvrier dont l'entreprise est inconnue ne doit être montré à personne. */
    public void remember(UUID workerId, String fullName, UUID companyId) {
        if (companyId == null) {
            return;
        }
        KnownWorker now = new KnownWorker(workerId, fullName, companyId);
        if (!workers.findById(workerId).equals(Optional.of(now))) {
            workers.save(now);
        }
    }

    public Optional<KnownWorker> find(UUID workerId) {
        return workers.findById(workerId);
    }

    public Optional<UUID> companyOf(UUID workerId) {
        return workers.findById(workerId).map(KnownWorker::companyId);
    }

    /** workforce répond 404 à cette entreprise : l'ouvrier est supprimé ou parti, la copie est périmée. */
    public void forget(UUID workerId, UUID companyId) {
        if (companyOf(workerId).filter(companyId::equals).isPresent()) {
            workers.deleteById(workerId);
        }
    }
}
