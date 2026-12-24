package com.dynamika.buildwise.identity.repository;

import com.dynamika.buildwise.identity.model.UserProfile;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {
    List<UserProfile> findByCompanyId(UUID companyId);

    boolean existsByCompanyId(UUID companyId);

    // Keycloak met les e-mails en minuscules : Ali@x.tn et ali@x.tn sont le même compte.
    boolean existsByEmailIgnoreCase(String email);

    Optional<UserProfile> findByKeycloakId(String keycloakId);
}
