package com.dynamika.buildwise.identity.service;

import com.dynamika.buildwise.identity.client.KeycloakAdminClient;
import com.dynamika.buildwise.identity.dto.MeUpdateRequest;
import com.dynamika.buildwise.identity.dto.RegistrationRequest;
import com.dynamika.buildwise.identity.dto.UserResponse;
import com.dynamika.buildwise.identity.dto.UserUpdateRequest;
import com.dynamika.buildwise.identity.events.UserDeleted;
import com.dynamika.buildwise.identity.events.UserRegistered;
import com.dynamika.buildwise.identity.events.UserUpserted;
import com.dynamika.buildwise.identity.exception.ConflictException;
import com.dynamika.buildwise.identity.exception.NotFoundException;
import com.dynamika.buildwise.identity.mapper.IdentityMapper;
import com.dynamika.buildwise.identity.model.Company;
import com.dynamika.buildwise.identity.model.PasswordLink;
import com.dynamika.buildwise.identity.model.UserProfile;
import com.dynamika.buildwise.identity.repository.CompanyRepository;
import com.dynamika.buildwise.identity.repository.UserProfileRepository;
import com.dynamika.buildwise.identity.security.RoleRules;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UserService implements IUserService {
    private final UserProfileRepository users;
    private final CompanyRepository companies;
    private final KeycloakAdminClient keycloak;
    private final IdentityMapper mapper;
    private final ApplicationEventPublisher events;

    public UserService(UserProfileRepository users, CompanyRepository companies, KeycloakAdminClient keycloak,
                       IdentityMapper mapper, ApplicationEventPublisher events) {
        this.users = users;
        this.companies = companies;
        this.keycloak = keycloak;
        this.mapper = mapper;
        this.events = events;
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> findAll(UUID companyId) {
        List<UserProfile> found = companyId == null ? users.findAll() : users.findByCompanyId(companyId);
        return found.stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse findById(UUID id) {
        return mapper.toResponse(find(id));
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse findByKeycloakId(String keycloakId) {
        return mapper.toResponse(findByAccount(keycloakId));
    }

    // Sans transaction autour : save fait la sienne et son commit a lieu dans le try. Avec une transaction sur toute
    // la méthode, l'insertion partirait après le return, et son échec laisserait un compte Keycloak sans profil.
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public UserResponse register(RegistrationRequest request) {
        RoleRules.checkSuperAdmin(request.role());
        Company company = findCompany(request.companyId());
        if (users.existsByEmailIgnoreCase(request.email())) {
            throw new ConflictException("e-mail déjà utilisé : " + request.email());
        }
        // sans mot de passe : un mot de passe au hasard, connu de personne ; la personne choisira le sien par un lien
        String password = request.password() == null ? PasswordLink.randomToken() : request.password();
        String keycloakId = keycloak.create(request.email(), request.fullName(), password, request.role(),
                company.getId());
        UserProfile saved;
        try {
            saved = users.save(mapper.toModel(request, keycloakId, company));
        } catch (RuntimeException e) {
            keycloak.undoCreate(keycloakId, e);
            throw e;
        }
        // Annonce interne, hors du try : elle ne doit jamais déclencher la suppression du compte.
        // events/EventRelay l'envoie à RabbitMQ s'il est activé (sinon rien).
        events.publishEvent(new UserRegistered(keycloakId, saved.getEmail(), company.getId()));
        events.publishEvent(new UserUpserted(keycloakId, company.getId(), saved.getRole()));
        return mapper.toResponse(saved);
    }

    // Si Keycloak échoue, l'exception annule la transaction : l'entité n'a pas encore été modifiée.
    @Override
    public UserResponse update(UUID id, UserUpdateRequest request) {
        UserProfile user = find(id);
        RoleRules.checkSuperAdmin(user.getRole(), request.role());
        Company company = findCompany(request.companyId());
        keycloak.update(user.getKeycloakId(), user.getEmail(), request.fullName(), user.getRole(), request.role(),
                company.getId());
        UserProfile saved = mapper.update(user, request, company);
        events.publishEvent(new UserUpserted(saved.getKeycloakId(), company.getId(), saved.getRole()));
        return mapper.toResponse(saved);
    }

    // le rôle est donné deux fois, identique : Keycloak ne touche pas aux rôles
    @Override
    public UserResponse updateMe(String keycloakId, MeUpdateRequest request) {
        UserProfile user = findByAccount(keycloakId);
        keycloak.update(keycloakId, user.getEmail(), request.fullName(), user.getRole(), user.getRole(),
                user.getCompany().getId());
        user.setFullName(request.fullName());
        user.setContactEmail(request.contactEmail());
        return mapper.toResponse(user);
    }

    @Override
    public void delete(UUID id) {
        UserProfile user = find(id);
        RoleRules.checkSuperAdmin(user.getRole());
        keycloak.delete(user.getKeycloakId());
        users.delete(user);
        events.publishEvent(new UserDeleted(user.getKeycloakId()));
    }

    /** Tous les comptes, pour un service qui ne les a pas vus arriver : voir events/Announcer. */
    @Transactional(readOnly = true)
    public void announceAll() {
        users.findAll().forEach(user -> events.publishEvent(
                new UserUpserted(user.getKeycloakId(), user.getCompany().getId(), user.getRole())));
    }

    private UserProfile find(UUID id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("utilisateur introuvable : " + id));
    }

    private UserProfile findByAccount(String keycloakId) {
        return users.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new NotFoundException("aucun profil pour ce compte : " + keycloakId));
    }

    private Company findCompany(UUID id) {
        return companies.findById(id).orElseThrow(() -> new NotFoundException("entreprise introuvable : " + id));
    }
}
