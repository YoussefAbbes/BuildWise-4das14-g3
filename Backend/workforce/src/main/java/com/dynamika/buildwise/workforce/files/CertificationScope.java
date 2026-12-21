package com.dynamika.buildwise.workforce.files;

import com.dynamika.buildwise.workforce.exception.NotFoundException;
import com.dynamika.buildwise.workforce.security.CompanyScope;
import com.dynamika.buildwise.workforce.service.IWorkerService;
import java.util.UUID;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Les certifications appartiennent à l'entreprise de leur ouvrier.
 * Spring appelle checkWorker avant chaque méthode de FileController, qui ne change pas.
 */
@ControllerAdvice(assignableTypes = FileController.class)
public class CertificationScope {
    private final IWorkerService workers;
    private final CompanyScope scope;

    public CertificationScope(IWorkerService workers, CompanyScope scope) {
        this.workers = workers;
        this.scope = scope;
    }

    @ModelAttribute
    void checkWorker(@PathVariable String workerId) {
        if (scope.companyId() == null) {
            return;
        }
        UUID id;
        try {
            id = UUID.fromString(workerId);
        } catch (IllegalArgumentException e) {
            throw new NotFoundException("ouvrier introuvable : " + workerId);
        }
        workers.findById(id);
    }
}
