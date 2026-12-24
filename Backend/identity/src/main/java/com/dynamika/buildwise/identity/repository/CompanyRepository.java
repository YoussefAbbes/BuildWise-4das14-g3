package com.dynamika.buildwise.identity.repository;

import com.dynamika.buildwise.identity.model.Company;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyRepository extends JpaRepository<Company, UUID> {
    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, UUID id);

    // Sur MySQL, la comparaison ignore aussi les accents, comme la colonne unique (utf8mb4_0900_ai_ci).
    Optional<Company> findFirstByNameIgnoreCase(String name);
}
