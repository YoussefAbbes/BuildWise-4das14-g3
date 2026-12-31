package com.dynamika.buildwise.identity.service;

import com.dynamika.buildwise.identity.client.KeycloakAdminClient;
import com.dynamika.buildwise.identity.client.KeycloakAuthClient;
import com.dynamika.buildwise.identity.dto.LinkInfoResponse;
import com.dynamika.buildwise.identity.dto.LinkResponse;
import com.dynamika.buildwise.identity.dto.PasswordChangeRequest;
import com.dynamika.buildwise.identity.dto.PasswordSetRequest;
import com.dynamika.buildwise.identity.enums.LinkPurpose;
import com.dynamika.buildwise.identity.exception.InvalidCredentialsException;
import com.dynamika.buildwise.identity.exception.NotFoundException;
import com.dynamika.buildwise.identity.mail.Mailer;
import com.dynamika.buildwise.identity.model.PasswordLink;
import com.dynamika.buildwise.identity.model.UserProfile;
import com.dynamika.buildwise.identity.repository.UserProfileRepository;
import com.dynamika.buildwise.identity.security.RoleRules;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

// Les méthodes qui envoient un e-mail n'ont pas @Transactional : elles l'envoient après le commit (tx), sans garder
// une connexion à la base pendant qu'un serveur d'e-mail répond.
@Service
public class PasswordService implements IPasswordService {
    private static final Duration WELCOME = Duration.ofHours(72);
    private static final Duration RESET = Duration.ofHours(1);
    private static final Duration UNSURE = Duration.ofHours(24);
    private static final Duration PAUSE = Duration.ofMinutes(2);

    private final UserProfileRepository users;
    private final KeycloakAdminClient keycloak;
    private final KeycloakAuthClient login;
    private final Mailer mailer;
    private final Background background;
    private final TransactionTemplate tx;

    public PasswordService(UserProfileRepository users, KeycloakAdminClient keycloak, KeycloakAuthClient login,
                           Mailer mailer, Background background, TransactionTemplate tx) {
        this.users = users;
        this.keycloak = keycloak;
        this.login = login;
        this.mailer = mailer;
        this.background = background;
        this.tx = tx;
    }

    // Tout se passe après la réponse, la recherche du compte comprise : le temps de réponse ne révèle rien.
    @Override
    public void forgot(String email) {
        background.run("mot de passe oublié", () -> {
            String token = PasswordLink.randomToken();
            // Sans adresse où écrire, pas de lien : il annulerait pour rien celui que l'administrateur a pu donner.
            Optional<UserProfile> user = tx.execute(status -> users.findWithLockByEmailIgnoreCase(email)
                    .filter(u -> mailer.addressOf(u) != null && pauseIsOver(u.getLink()))
                    .map(u -> {
                        u.setLink(PasswordLink.of(token, LinkPurpose.RESET, RESET));
                        return u;
                    }));
            user.ifPresent(u -> mailer.sendLink(u, token));
        });
    }

    private static boolean pauseIsOver(PasswordLink last) {
        return last == null || last.createdAt().plus(PAUSE).isBefore(Instant.now());
    }

    @Override
    @Transactional(readOnly = true)
    public LinkInfoResponse findLink(String token) {
        UserProfile user = usable(users.findByLinkHash(PasswordLink.hash(token)));
        return new LinkInfoResponse(user.getFullName(), user.getEmail(), user.getLink().purpose(),
                user.getLink().expiresAt());
    }

    // La ligne reste réservée pendant l'appel à Keycloak : de deux envois du même lien, un seul réussit.
    // Une erreur annule tout et le lien reste utilisable.
    @Override
    public void set(PasswordSetRequest request) {
        boolean[] first = new boolean[1];
        UserProfile user = tx.execute(status -> {
            UserProfile found = usable(users.findWithLockByLinkHash(PasswordLink.hash(request.token())));
            first[0] = found.getLink().purpose() == LinkPurpose.WELCOME;
            keycloak.setPassword(found.getKeycloakId(), request.password());
            keycloak.closeSessions(found.getKeycloakId());
            found.passwordChosen();
            return found;
        });
        if (!first[0]) tellChanged(user);   // un premier mot de passe n'est pas un changement
    }

    private void tellChanged(UserProfile user) {
        background.run("mot de passe changé", () -> mailer.sendChanged(user));
    }

    private static UserProfile usable(Optional<UserProfile> found) {
        return found.filter(u -> u.getLink().expiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new NotFoundException("Ce lien n'est plus valable : demandez-en un nouveau."));
    }

    // Se connecter est la seule façon de vérifier un mot de passe auprès de Keycloak ; la session ouverte pour cela est
    // refermée aussitôt. 403 et non 401 : sur un 401, le front renouvelle son jeton et recommence.
    @Override
    public void change(String keycloakId, PasswordChangeRequest request) {
        tellChanged(tx.execute(status -> {
            UserProfile user = users.findByKeycloakId(keycloakId)
                    .orElseThrow(() -> new NotFoundException("aucun profil pour ce compte : " + keycloakId));
            try {
                login.logout(login.login(user.getEmail(), request.currentPassword()).refreshToken());
            } catch (InvalidCredentialsException e) {
                throw new AccessDeniedException("Le mot de passe actuel est incorrect.");
            }
            keycloak.setPassword(keycloakId, request.newPassword());
            user.passwordChosen();
            return user;
        }));
    }

    @Override
    public LinkResponse newLink(UUID userId) {
        String[] token = new String[1];
        UserProfile user = tx.execute(status -> {
            UserProfile found = users.findWithLockById(userId)
                    .orElseThrow(() -> new NotFoundException("utilisateur introuvable : " + userId));
            RoleRules.checkSuperAdmin(found.getRole());   // ce lien ouvre le compte
            token[0] = prepareLink(found);
            return found;
        });
        return sendLink(user, token[0]);
    }

    @Override
    public String prepareLink(UserProfile user) {
        String token = PasswordLink.randomToken();
        Boolean chosen = user.getPasswordChosen();
        user.setLink(Boolean.FALSE.equals(chosen)
                ? PasswordLink.of(token, LinkPurpose.WELCOME, WELCOME)
                : PasswordLink.of(token, LinkPurpose.RESET, chosen == null ? UNSURE : RESET));
        return token;
    }

    @Override
    public LinkResponse sendLink(UserProfile user, String token) {
        String sentTo = mailer.sendLink(user, token);
        return new LinkResponse(token, user.getLink().expiresAt(), sentTo != null, sentTo);
    }
}
