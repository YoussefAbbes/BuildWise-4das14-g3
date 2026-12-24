package com.dynamika.buildwise.planning.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** Qui a créé une tâche, et quand. Table à part : Task ne change pas. */
@Entity
@Table(name = "task_origin")
public class TaskOrigin {

    @Id
    private UUID taskId;

    // task_origin.task_id -> task.id. La base supprime la ligne avec sa tâche, aussi quand la phase ou le chantier part.
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "task_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Task task;

    // L'id du compte Keycloak : le "sub" du jeton.
    @Column(nullable = false)
    private String createdBy;

    @Column(nullable = false)
    private Instant createdAt;

    protected TaskOrigin() {
    }

    public TaskOrigin(Task task, String createdBy, Instant createdAt) {
        this.task = task;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public UUID getTaskId() { return taskId; }

    public String getCreatedBy() { return createdBy; }

    public Instant getCreatedAt() { return createdAt; }
}
