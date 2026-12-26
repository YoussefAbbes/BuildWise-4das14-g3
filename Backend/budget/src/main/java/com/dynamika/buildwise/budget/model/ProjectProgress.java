package com.dynamika.buildwise.budget.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/** L'avancement d'un chantier, copié de planning : un événement arrive sans jeton, il ne peut pas le lui demander. */
@Entity
@Table(name = "project_progress")
public class ProjectProgress {
    @Id
    private UUID projectId;

    @Column(nullable = false)
    private int progress;

    protected ProjectProgress() {
    }

    public ProjectProgress(UUID projectId, int progress) {
        this.projectId = projectId;
        this.progress = progress;
    }

    public UUID getProjectId() { return projectId; }

    public int getProgress() { return progress; }
}
