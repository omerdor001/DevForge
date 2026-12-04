package com.devforge.idea.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

import com.devforge.common.domain.ProjectDuration;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * A generated project idea, owned by the user it was generated for. Queryable attributes are
 * columns; the narrative sections live in {@link #details} (JSONB, see {@link IdeaDetails}).
 */
@Entity
@Table(name = "project_ideas")
public class ProjectIdea implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "discovery_request_id", updatable = false)
    private UUID discoveryRequestId;

    @Column(name = "parent_idea_id", updatable = false)
    private UUID parentIdeaId;

    @Column(nullable = false)
    private int rank;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 500)
    private String summary;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Difficulty difficulty;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ProjectDuration duration;

    @Column(name = "estimated_hours", nullable = false)
    private int estimatedHours;

    @Enumerated(EnumType.STRING)
    @Column(name = "project_type", nullable = false, length = 30)
    private ProjectType projectType;

    @Column(nullable = false, length = 80)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Complexity complexity;

    @Column(name = "match_explanation", nullable = false, length = 1000)
    private String matchExplanation;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String details;

    @Column(name = "details_schema_version", nullable = false)
    private int detailsSchemaVersion;

    @ElementCollection
    @CollectionTable(name = "project_features", joinColumns = @JoinColumn(name = "idea_id"))
    @OrderColumn(name = "position")
    private List<IdeaFeature> features = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "project_technologies", joinColumns = @JoinColumn(name = "idea_id"))
    private Set<IdeaTechnology> technologies = new HashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Ids are assigned in the constructor, so tell Spring Data when a row is new (insert, no merge). */
    @Transient
    private boolean persisted;

    protected ProjectIdea() {
    }

    @PostLoad
    @PostPersist
    void markPersisted() {
        this.persisted = true;
    }

    @Override
    public boolean isNew() {
        return !persisted;
    }

    /** All arguments are expected to be validated and sanitised by the caller. */
    public ProjectIdea(UUID userId, UUID discoveryRequestId, UUID parentIdeaId, int rank, String title,
            String summary, Difficulty difficulty, ProjectDuration duration, int estimatedHours,
            ProjectType projectType, String category, Complexity complexity, String matchExplanation,
            String detailsJson, List<IdeaFeature> features, Set<IdeaTechnology> technologies) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.discoveryRequestId = discoveryRequestId;
        this.parentIdeaId = parentIdeaId;
        this.rank = rank;
        this.title = title;
        this.summary = summary;
        this.difficulty = difficulty;
        this.duration = duration;
        this.estimatedHours = estimatedHours;
        this.projectType = projectType;
        this.category = category;
        this.complexity = complexity;
        this.matchExplanation = matchExplanation;
        this.details = detailsJson;
        this.detailsSchemaVersion = IdeaDetails.SCHEMA_VERSION;
        this.features.addAll(features);
        this.technologies.addAll(technologies);
    }

    @Override
    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getDiscoveryRequestId() {
        return discoveryRequestId;
    }

    public UUID getParentIdeaId() {
        return parentIdeaId;
    }

    public int getRank() {
        return rank;
    }

    public String getTitle() {
        return title;
    }

    public String getSummary() {
        return summary;
    }

    public Difficulty getDifficulty() {
        return difficulty;
    }

    public ProjectDuration getDuration() {
        return duration;
    }

    public int getEstimatedHours() {
        return estimatedHours;
    }

    public ProjectType getProjectType() {
        return projectType;
    }

    public String getCategory() {
        return category;
    }

    public Complexity getComplexity() {
        return complexity;
    }

    public String getMatchExplanation() {
        return matchExplanation;
    }

    public String getDetailsJson() {
        return details;
    }

    public int getDetailsSchemaVersion() {
        return detailsSchemaVersion;
    }

    public List<IdeaFeature> getFeatures() {
        return List.copyOf(features);
    }

    public Set<IdeaTechnology> getTechnologies() {
        return Set.copyOf(technologies);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
