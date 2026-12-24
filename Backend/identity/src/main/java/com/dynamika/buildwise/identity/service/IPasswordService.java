package com.dynamika.buildwise.identity.service;

import com.dynamika.buildwise.identity.dto.LinkInfoResponse;
import com.dynamika.buildwise.identity.dto.LinkResponse;
import com.dynamika.buildwise.identity.dto.PasswordChangeRequest;
import com.dynamika.buildwise.identity.dto.PasswordSetRequest;
import com.dynamika.buildwise.identity.model.UserProfile;
import java.util.UUID;

public interface IPasswordService {
    /** Envoie un lien si le compte existe ; répond tout de suite et ne dit jamais si c'est le cas. */
    void forgot(String email);

    /** 404, avec le même message, pour un lien inconnu, utilisé ou expiré. */
    LinkInfoResponse findLink(String token);

    /** Pose le mot de passe et ferme les sessions ; le lien reste utilisable si Keycloak refuse ou ne répond pas. */
    void set(PasswordSetRequest request);

    /** 403 si le mot de passe actuel est faux. */
    void change(String keycloakId, PasswordChangeRequest request);

    /** Un nouveau lien pour cette personne ; le précédent ne marche plus. */
    LinkResponse newLink(UUID userId);

    /** Pose un nouveau lien sur ce profil, dans la transaction de l'appelant, et rend son jeton. */
    String prepareLink(UserProfile user);

    /** Envoie par e-mail le lien posé par prepareLink ; à appeler après le commit. */
    LinkResponse sendLink(UserProfile user, String token);
}
