package com.dynamika.buildwise.identity.controller;

import com.dynamika.buildwise.identity.dto.CompanyRequest;
import com.dynamika.buildwise.identity.dto.CompanyResponse;
import com.dynamika.buildwise.identity.service.ICompanyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/companies")
@Tag(name = "Companies", description = "Les entreprises")
public class CompanyController {
    private static final Logger log = LoggerFactory.getLogger(CompanyController.class);

    private final ICompanyService service;
    private final int port;

    public CompanyController(ICompanyService service, @Value("${server.port}") int port) {
        this.service = service;
        this.port = port;
    }

    @GetMapping
    @Operation(summary = "Lister les entreprises")
    public List<CompanyResponse> findAll() {
        log.info("requête reçue sur le port {}", port);   // pour voir la Gateway alterner entre deux instances
        return service.findAll();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lire une entreprise", description = "404 si l'entreprise n'existe pas.")
    public CompanyResponse findById(@PathVariable UUID id) {
        log.info("requête reçue sur le port {}", port);
        return service.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer une entreprise", description = "409 si une autre entreprise porte déjà ce nom.")
    public CompanyResponse create(@Valid @RequestBody CompanyRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier une entreprise", description = "409 si une autre entreprise porte déjà ce nom.")
    public CompanyResponse update(@PathVariable UUID id, @Valid @RequestBody CompanyRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une entreprise", description = "409 si elle a encore des utilisateurs.")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
