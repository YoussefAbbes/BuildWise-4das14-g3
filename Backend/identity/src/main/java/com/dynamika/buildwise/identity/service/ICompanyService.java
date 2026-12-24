package com.dynamika.buildwise.identity.service;

import com.dynamika.buildwise.identity.dto.CompanyRequest;
import com.dynamika.buildwise.identity.dto.CompanyResponse;
import java.util.List;
import java.util.UUID;

public interface ICompanyService {
    List<CompanyResponse> findAll();

    CompanyResponse findById(UUID id);

    /** 409 si une autre entreprise porte déjà ce nom. */
    CompanyResponse create(CompanyRequest request);

    /** 409 si une autre entreprise porte déjà ce nom. */
    CompanyResponse update(UUID id, CompanyRequest request);

    /** 409 si l'entreprise a encore des utilisateurs. */
    void delete(UUID id);
}
