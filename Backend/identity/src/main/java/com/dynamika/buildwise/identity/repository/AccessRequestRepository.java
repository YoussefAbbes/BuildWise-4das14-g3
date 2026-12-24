package com.dynamika.buildwise.identity.repository;

import com.dynamika.buildwise.identity.enums.AccessRequestStatus;
import com.dynamika.buildwise.identity.model.AccessRequest;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface AccessRequestRepository extends JpaRepository<AccessRequest, UUID> {
    long countByStatus(AccessRequestStatus status);

    boolean existsByPendingEmail(String pendingEmail);

    List<AccessRequest> findAllByOrderByCreatedAtDesc();

    List<AccessRequest> findByStatusOrderByCreatedAtDesc(AccessRequestStatus status);

    // la ligne est réservée jusqu'à la fin de la transaction : deux administrateurs ne décident pas en même temps
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AccessRequest> findWithLockById(UUID id);
}
