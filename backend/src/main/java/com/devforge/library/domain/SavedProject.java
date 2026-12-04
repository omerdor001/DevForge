package com.devforge.library.domain;

import java.time.Instant;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.devforge.common.domain.ProjectStatus;
import com.devforge.idea.domain.ProjectIdea;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * An idea the user saved to their library, with the user's own status, favorite flag and notes.
 * Rows are created through {@code SavedProjectRepository#insertIfAbsent} so saving is idempotent
 * even under concurrent requests.
 */
@Entity
@Table(name = "saved_projects")
public class SavedProject {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idea_id", nullable = false, updatable = false)
    private ProjectIdea idea;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProjectStatus status;

    @Column(nullable = false)
    private boolean favorite;

    @Column(length = 10_000)
    private String notes;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "status_changed_at", nullable = false)
    private Instant statusChangedAt;

    protected SavedProject() {
    }

    public void changeStatus(ProjectStatus newStatus, Instant now) {
        if (newStatus != status) {
            this.status = newStatus;
            this.statusChangedAt = now;
        }
    }

    public void setFavorite(boolean favorite) {
        this.favorite = favorite;
    }

    public void setNotes(@Nullable String notes) {
        this.notes = notes;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public ProjectIdea getIdea() {
        return idea;
    }

    public UUID getIdeaId() {
        return idea.getId();
    }

    public ProjectStatus getStatus() {
        return status;
    }

    public boolean isFavorite() {
        return favorite;
    }

    public @Nullable String getNotes() {
        return notes;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getStatusChangedAt() {
        return statusChangedAt;
    }
}
