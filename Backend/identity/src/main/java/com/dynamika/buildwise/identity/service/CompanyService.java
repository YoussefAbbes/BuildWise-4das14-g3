package com.dynamika.buildwise.identity.service;

import com.dynamika.buildwise.identity.dto.CompanyRequest;
import com.dynamika.buildwise.identity.dto.CompanyResponse;
import com.dynamika.buildwise.identity.exception.ConflictException;
import com.dynamika.buildwise.identity.exception.NotFoundException;
import com.dynamika.buildwise.identity.mapper.IdentityMapper;
import com.dynamika.buildwise.identity.model.Company;
import com.dynamika.buildwise.identity.repository.CompanyRepository;
import com.dynamika.buildwise.identity.repository.UserProfileRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CompanyService implements ICompanyService {
    private final CompanyRepository companies;
    private final UserProfileRepository users;
    private final IdentityMapper mapper;

    public CompanyService(CompanyRepository companies, UserProfileRepository users, IdentityMapper mapper) {
        this.companies = companies;
        this.users = users;
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompanyResponse> findAll() {
        return companies.findAll().stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CompanyResponse findById(UUID id) {
        return mapper.toResponse(find(id));
    }

    // Hibernate génère l'UUID au save.
    @Override
    public CompanyResponse create(CompanyRequest request) {
        if (companies.existsByName(request.name())) {
            throw new ConflictException("une entreprise porte déjà ce nom : " + request.name());
        }
        return mapper.toResponse(companies.save(mapper.toModel(request)));
    }

    // L'entité chargée est suivie par Hibernate : les changements sont écrits au commit, sans save.
    @Override
    public CompanyResponse update(UUID id, CompanyRequest request) {
        Company company = find(id);
        if (companies.existsByNameAndIdNot(request.name(), id)) {
            throw new ConflictException("une entreprise porte déjà ce nom : " + request.name());
        }
        return mapper.toResponse(mapper.update(company, request));
    }

    @Override
    public void delete(UUID id) {
        Company company = find(id);
        if (users.existsByCompanyId(id)) {
            throw new ConflictException("l'entreprise a encore des utilisateurs : " + id);
        }
        companies.delete(company);
    }

    private Company find(UUID id) {
        return companies.findById(id).orElseThrow(() -> new NotFoundException("entreprise introuvable : " + id));
    }
}
