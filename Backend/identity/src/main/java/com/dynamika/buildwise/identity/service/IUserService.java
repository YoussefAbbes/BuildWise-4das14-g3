package com.dynamika.buildwise.identity.service;

import com.dynamika.buildwise.identity.dto.MeUpdateRequest;
import com.dynamika.buildwise.identity.dto.RegistrationRequest;
import com.dynamika.buildwise.identity.dto.UserResponse;
import com.dynamika.buildwise.identity.dto.UserUpdateRequest;
import java.util.List;
import java.util.UUID;

public interface IUserService {
    /** companyId null : tous les utilisateurs. */
    List<UserResponse> findAll(UUID companyId);

    UserResponse findById(UUID id);

    /** keycloakId = champ "sub" du jeton ; 404 si aucun profil n'a ce compte. */
    UserResponse findByKeycloakId(String keycloakId);

    /** Crée le compte Keycloak puis le profil ; le compte est supprimé si le profil ne peut pas être enregistré. */
    UserResponse register(RegistrationRequest request);

    /** Keycloak d'abord, la base ensuite : Keycloak éteint = 503 et rien ne change dans la base. */
    UserResponse update(UUID id, UserUpdateRequest request);

    /** Son propre profil : nom (Keycloak d'abord) et adresse personnelle ; ni le rôle ni l'entreprise. */
    UserResponse updateMe(String keycloakId, MeUpdateRequest request);

    /** Supprime le compte Keycloak, puis le profil. */
    void delete(UUID id);
}
