package com.dynamika.buildwise.planning.model;

import com.dynamika.buildwise.planning.enums.Skill;
import com.dynamika.buildwise.planning.enums.TaskStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "task")
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private LocalDate plannedEnd;

    // Avancement en pourcentage, de 0 à 100.
    @Column(nullable = false)
    private int progress;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TaskStatus status;

    // Le métier qu'il faut pour cette tâche ; null = n'importe quel ouvrier.
    @Enumerated(EnumType.STRING)
    private Skill requiredSkill;

    /** Côté propriétaire : task.phase_id -> phase.id. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "phase_id")
    private Phase phase;

    public Task() {
    }

    public UUID getId() { return id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public LocalDate getPlannedEnd() { return plannedEnd; }
    public void setPlannedEnd(LocalDate plannedEnd) { this.plannedEnd = plannedEnd; }

    public int getProgress() { return progress; }
    public void setProgress(int progress) { this.progress = progress; }

    public TaskStatus getStatus() { return status; }
    public void setStatus(TaskStatus status) { this.status = status; }

    public Skill getRequiredSkill() { return requiredSkill; }
    public void setRequiredSkill(Skill requiredSkill) { this.requiredSkill = requiredSkill; }

    public Phase getPhase() { return phase; }
    public void setPhase(Phase phase) { this.phase = phase; }
}
