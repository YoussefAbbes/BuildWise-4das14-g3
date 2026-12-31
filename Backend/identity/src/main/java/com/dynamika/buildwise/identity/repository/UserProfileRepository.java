package com.dynamika.buildwise.identity.repository;

import com.dynamika.buildwise.identity.enums.Role;
import com.dynamika.buildwise.identity.model.UserProfile;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {
    List<UserProfile> findByCompanyId(UUID companyId);

    boolean existsByCompanyId(UUID companyId);

    // Keycloak met les e-mails en minuscules : Ali@x.tn et ali@x.tn sont le même compte.
    boolean existsByEmailIgnoreCase(String email);

    Optional<UserProfile> findByKeycloakId(String keycloakId);

    List<UserProfile> findByRoleIn(List<Role> roles);

    Optional<UserProfile> findByLinkHash(String hash);

    // WithLock (select ... for update) : la ligne est réservée jusqu'à la fin de la transaction. Deux utilisations du
    // même lien, ou deux demandes de lien pour la même personne, passent l'une après l'autre.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<UserProfile> findWithLockByLinkHash(String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<UserProfile> findWithLockById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<UserProfile> findWithLockByEmailIgnoreCase(String email);
}
