package com.dynamika.buildwise.budget.repository;

import com.dynamika.buildwise.budget.model.ProjectProgress;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectProgressRepository extends JpaRepository<ProjectProgress, UUID> {}
