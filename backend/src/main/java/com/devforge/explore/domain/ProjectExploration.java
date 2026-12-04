package com.devforge.explore.domain;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * A comparison, Architecture Challenge or stack experiment and the asynchronous job that produces
 * it. {@code input} holds the user's parameters, {@code content} the validated, sanitised result.
 */
@Entity
@Table(name = "project_explorations")
public class ProjectExploration {

    /** Link to an idea the exploration is about; deleted with the idea. */
    @Embeddable
    public record IdeaLink(@Column(name = "idea_id", nullable = false) UUID ideaId,
            @Column(nullable = false) int position) {
    }

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private ExplorationKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ExplorationStatus status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", updatable = false)
    private String input;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String content;

    @Column(name = "error_code", length = 40)
    private String errorCode;

    @Column(name = "prompt_id", length = 60)
    private String promptId;

    @Column(name = "prompt_version")
    private Integer promptVersion;

    @Column(length = 60)
    private String model;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "exploration_ideas", joinColumns = @JoinColumn(name = "exploration_id"))
    private Set<IdeaLink> ideas = new HashSet<>();

    @Version
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected ProjectExploration() {
    }

    public ProjectExploration(UUID userId, ExplorationKind kind, List<UUID> ideaIds, String inputJson) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.kind = kind;
        this.input = inputJson;
        this.status = ExplorationStatus.PENDING;
        for (int i = 0; i < ideaIds.size(); i++) {
            ideas.add(new IdeaLink(ideaIds.get(i), i));
        }
    }

    public void start(String promptId, int promptVersion) {
        this.status = ExplorationStatus.RUNNING;
        this.promptId = promptId;
        this.promptVersion = promptVersion;
    }

    public void succeed(String contentJson, String model, Instant now) {
        this.status = ExplorationStatus.SUCCEEDED;
        this.content = contentJson;
        this.model = model;
        this.completedAt = now;
    }

    public void fail(String errorCode, Instant now) {
        this.status = ExplorationStatus.FAILED;
        this.errorCode = errorCode;
        this.completedAt = now;
    }

    public boolean isActive() {
        return status == ExplorationStatus.PENDING || status == ExplorationStatus.RUNNING;
    }

    /** Ids of the linked ideas that still exist, in their original order. */
    public List<UUID> getIdeaIds() {
        return ideas.stream().sorted(Comparator.comparingInt(IdeaLink::position)).map(IdeaLink::ideaId).toList();
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public ExplorationKind getKind() {
        return kind;
    }

    public ExplorationStatus getStatus() {
        return status;
    }

    public String getInputJson() {
        return input;
    }

    public String getContentJson() {
        return content;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
