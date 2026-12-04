package com.devforge.roadmap.domain;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.devforge.common.domain.ProjectDuration;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * One version of an idea's roadmap and the asynchronous job that generates it. A new version
 * becomes current only when it succeeds, so a failed regeneration never hides a working roadmap.
 */
@Entity
@Table(name = "project_roadmaps")
public class ProjectRoadmap {

    @Id
    private UUID id;

    @Column(name = "idea_id", nullable = false, updatable = false)
    private UUID ideaId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "version_no", nullable = false, updatable = false)
    private int versionNo;

    @Column(name = "is_current", nullable = false)
    private boolean current;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RoadmapStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private ProjectDuration timeframe;

    @Column(name = "hours_per_week", nullable = false, updatable = false)
    private int hoursPerWeek;

    @Column(name = "refinement_text", length = 500, updatable = false)
    private String refinementText;

    @Column(length = 2000)
    private String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String assumptions;

    @Column(name = "error_code", length = 40)
    private String errorCode;

    @Column(name = "prompt_id", length = 60)
    private String promptId;

    @Column(name = "prompt_version")
    private Integer promptVersion;

    @Column(length = 60)
    private String model;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected ProjectRoadmap() {
    }

    public ProjectRoadmap(UUID ideaId, UUID userId, int versionNo, ProjectDuration timeframe, int hoursPerWeek,
            String refinementText) {
        this.id = UUID.randomUUID();
        this.ideaId = ideaId;
        this.userId = userId;
        this.versionNo = versionNo;
        this.timeframe = timeframe;
        this.hoursPerWeek = hoursPerWeek;
        this.refinementText = refinementText;
        this.status = RoadmapStatus.PENDING;
    }

    public void start(String promptId, int promptVersion) {
        this.status = RoadmapStatus.RUNNING;
        this.promptId = promptId;
        this.promptVersion = promptVersion;
    }

    public void succeed(String summary, String assumptionsJson, String model, Instant now) {
        this.status = RoadmapStatus.SUCCEEDED;
        this.summary = summary;
        this.assumptions = assumptionsJson;
        this.model = model;
        this.completedAt = now;
        this.current = true;
    }

    public void fail(String errorCode, Instant now) {
        this.status = RoadmapStatus.FAILED;
        this.errorCode = errorCode;
        this.completedAt = now;
    }

    public void retire() {
        this.current = false;
    }

    /** Hours available for the whole project, from the timeframe and weekly availability. */
    public int budgetHours() {
        return RoadmapBudget.hours(timeframe, hoursPerWeek);
    }

    public boolean isActive() {
        return status == RoadmapStatus.PENDING || status == RoadmapStatus.RUNNING;
    }

    public UUID getId() {
        return id;
    }

    public UUID getIdeaId() {
        return ideaId;
    }

    public UUID getUserId() {
        return userId;
    }

    public int getVersionNo() {
        return versionNo;
    }

    public boolean isCurrent() {
        return current;
    }

    public RoadmapStatus getStatus() {
        return status;
    }

    public ProjectDuration getTimeframe() {
        return timeframe;
    }

    public int getHoursPerWeek() {
        return hoursPerWeek;
    }

    public String getRefinementText() {
        return refinementText;
    }

    public String getSummary() {
        return summary;
    }

    public String getAssumptionsJson() {
        return assumptions;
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
