package com.dynamika.buildwise.budget.repository;

import com.dynamika.buildwise.budget.enums.Category;
import com.dynamika.buildwise.budget.model.BudgetLine;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BudgetLineRepository extends JpaRepository<BudgetLine, UUID> {
    List<BudgetLine> findByProjectId(UUID projectId);

    // La ligne qui reçoit un coût venu d'un événement (la première si le chantier en a plusieurs).
    Optional<BudgetLine> findFirstByProjectIdAndCategory(UUID projectId, Category category);

    // La somme est faite par la base ; 0 si le chantier n'a aucune ligne.
    @Query("select coalesce(sum(b.amount), 0) from BudgetLine b where b.projectId = ?1")
    BigDecimal total(UUID projectId);

    @Query("select distinct b.projectId from BudgetLine b")
    List<UUID> projectIds();
}
