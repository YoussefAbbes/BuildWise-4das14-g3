package com.dynamika.buildwise.identity.service;

import com.dynamika.buildwise.identity.client.KeycloakAdminClient;
import com.dynamika.buildwise.identity.dto.AcceptRequest;
import com.dynamika.buildwise.identity.dto.AcceptedResponse;
import com.dynamika.buildwise.identity.dto.AccessRequestForm;
import com.dynamika.buildwise.identity.dto.AccessRequestResponse;
import com.dynamika.buildwise.identity.dto.CompanyRequest;
import com.dynamika.buildwise.identity.dto.RegistrationRequest;
import com.dynamika.buildwise.identity.enums.AccessRequestStatus;
import com.dynamika.buildwise.identity.enums.Role;
import com.dynamika.buildwise.identity.events.AccessRequested;
import com.dynamika.buildwise.identity.events.UserRegistered;
import com.dynamika.buildwise.identity.events.UserUpserted;
import com.dynamika.buildwise.identity.exception.ConflictException;
import com.dynamika.buildwise.identity.exception.NotFoundException;
import com.dynamika.buildwise.identity.exception.TooManyRequestsException;
import com.dynamika.buildwise.identity.mail.Mailer;
import com.dynamika.buildwise.identity.mapper.IdentityMapper;
import com.dynamika.buildwise.identity.model.AccessRequest;
import com.dynamika.buildwise.identity.model.Company;
import com.dynamika.buildwise.identity.model.PasswordLink;
import com.dynamika.buildwise.identity.model.UserProfile;
import com.dynamika.buildwise.identity.repository.AccessRequestRepository;
import com.dynamika.buildwise.identity.repository.CompanyRepository;
import com.dynamika.buildwise.identity.repository.UserProfileRepository;
import com.dynamika.buildwise.identity.security.RoleRules;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AccessRequestService implements IAccessRequestService {
    static final int MAX_PENDING = 200;

    private final AccessRequestRepository requests;
    private final UserProfileRepository users;
    private final CompanyRepository companies;
    private final KeycloakAdminClient keycloak;
    private final IPasswordService passwords;
    private final Mailer mailer;
    private final IdentityMapper mapper;
    private final ApplicationEventPublisher events;
    private final Background background;
    private final TransactionTemplate tx;

    public AccessRequestService(AccessRequestRepository requests, UserProfileRepository users,
                                CompanyRepository companies, KeycloakAdminClient keycloak, IPasswordService passwords,
                                Mailer mailer, IdentityMapper mapper, ApplicationEventPublisher events,
                                Background background, TransactionTemplate tx) {
        this.requests = requests;
        this.users = users;
        this.companies = companies;
        this.keycloak = keycloak;
        this.passwords = passwords;
        this.mailer = mailer;
        this.mapper = mapper;
        this.events = events;
        this.background = background;
        this.tx = tx;
    }

    // Gardée même si l'e-mail a déjà un compte : seul l'administrateur le saura (409 en l'acceptant).
    @Override
    public void submit(AccessRequestForm form) {
        // la limite d'abord : le 429 est le même pour un e-mail connu ou non
        if (requests.countByStatus(AccessRequestStatus.PENDING) >= MAX_PENDING) {
            throw new TooManyRequestsException("Trop de demandes sont en attente, réessayez plus tard.");
        }
        if (requests.existsByPendingEmail(AccessRequest.pendingKey(form.email()))) return;
        AccessRequest saved;
        try {
            saved = requests.save(new AccessRequest(form.companyName(), form.city(), form.fullName(), form.email(),
                    Role.valueOf(form.role()), form.message()));
        } catch (DataIntegrityViolationException e) {
            return;   // la même demande est arrivée deux fois en même temps : la première suffit
        }
        background.run("annonce d'une demande d'accès", () -> events.publishEvent(new AccessRequested(saved.getId(),
                saved.getCompanyName(), saved.getFullName(),
                users.findByRoleIn(List.of(Role.ADMIN, Role.SUPER_ADMIN)).stream()
                        .map(UserProfile::getKeycloakId).toList())));
    }

    @Override
    public List<AccessRequestResponse> findAll(AccessRequestStatus status) {
        List<AccessRequest> found = status == null ? requests.findAllByOrderByCreatedAtDesc()
                : requests.findByStatusOrderByCreatedAtDesc(status);
        return found.stream().map(this::response).toList();
    }

    private record Opened(UserProfile user, String token) {}

    // Tout dans une transaction, la demande réservée : un échec annule l'entreprise, le profil et la décision. Keycloak
    // n'en fait pas partie : le compte créé est supprimé à la main, même si c'est le commit qui échoue.
    @Override
    public AcceptedResponse accept(UUID id, AcceptRequest decision) {
        RoleRules.checkSuperAdmin(decision.role());
        AtomicReference<String> account = new AtomicReference<>();
        Opened opened;
        try {
            opened = tx.execute(status -> {
                AccessRequest request = pending(id);
                if (users.existsByEmailIgnoreCase(request.getEmail())) {
                    throw new ConflictException("e-mail déjà utilisé : " + request.getEmail());
                }
                Company company = company(request, decision.companyId());
                account.set(keycloak.create(request.getEmail(), request.getFullName(), PasswordLink.randomToken(),
                        decision.role(), company.getId()));
                UserProfile user = users.save(mapper.toModel(new RegistrationRequest(request.getEmail(),
                        request.getFullName(), null, decision.role(), company.getId(), null), account.get(), company));
                String token = passwords.prepareLink(user);
                request.decide(AccessRequestStatus.ACCEPTED);
                return new Opened(user, token);
            });
        } catch (RuntimeException e) {
            if (account.get() != null) keycloak.undoCreate(account.get(), e);
            throw e;
        }
        UserProfile user = opened.user();
        background.run("annonce d'une inscription", () -> {
            events.publishEvent(new UserRegistered(user.getKeycloakId(), user.getEmail(), user.getCompany().getId()));
            events.publishEvent(new UserUpserted(user.getKeycloakId(), user.getCompany().getId(), user.getRole()));
        });
        return new AcceptedResponse(mapper.toResponse(user), passwords.sendLink(user, opened.token()));
    }

    private Company company(AccessRequest request, UUID companyId) {
        if (companyId != null) {
            return companies.findById(companyId)
                    .orElseThrow(() -> new NotFoundException("entreprise introuvable : " + companyId));
        }
        return companies.findFirstByNameIgnoreCase(request.getCompanyName()).orElseGet(() -> companies.save(
                mapper.toModel(new CompanyRequest(request.getCompanyName(), request.getCity()))));
    }

    @Override
    public AccessRequestResponse refuse(UUID id) {
        AccessRequest refused = tx.execute(status -> {
            AccessRequest request = pending(id);
            request.decide(AccessRequestStatus.REFUSED);
            return request;
        });
        background.run("réponse à une demande d'accès", () -> mailer.sendRefusal(refused.getEmail()));
        return response(refused);
    }

    private AccessRequest pending(UUID id) {
        AccessRequest request = requests.findWithLockById(id)
                .orElseThrow(() -> new NotFoundException("demande introuvable : " + id));
        if (request.getStatus() != AccessRequestStatus.PENDING) {
            throw new ConflictException("cette demande est déjà décidée");
        }
        return request;
    }

    private AccessRequestResponse response(AccessRequest request) {
        return mapper.toResponse(request, companies.findFirstByNameIgnoreCase(request.getCompanyName())
                .map(Company::getId).orElse(null));
    }
}
