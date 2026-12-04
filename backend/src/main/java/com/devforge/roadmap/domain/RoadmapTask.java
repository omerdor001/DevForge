package com.devforge.roadmap.domain;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;

import org.springframework.data.domain.Persistable;

/**
 * A roadmap task. Text is sanitised by the caller. {@code position} orders tasks within a phase
 * (0-based, contiguous); dependencies point at other tasks of the same roadmap.
 */
@Entity
@Table(name = "roadmap_tasks")
public class RoadmapTask implements Persistable<UUID> {

    public static final int MAX_TITLE = 160;
    public static final int MAX_DESCRIPTION = 2000;
    public static final int MAX_CRITERION = 300;
    public static final int MAX_CRITERIA = 10;
    public static final int MAX_EFFORT = 200;

    @Id
    private UUID id;

    @Column(name = "roadmap_id", nullable = false, updatable = false)
    private UUID roadmapId;

    @Column(name = "phase_id", nullable = false)
    private UUID phaseId;

    @Column(nullable = false, length = MAX_TITLE)
    private String title;

    @Column(nullable = false, length = MAX_DESCRIPTION)
    private String description;

    @Column(name = "effort_hours", nullable = false)
    private int effortHours;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TaskPriority priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private TaskStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TaskScope scope;

    /** JSON array of strings. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "acceptance_criteria", nullable = false, columnDefinition = "jsonb")
    private String acceptanceCriteria;

    @Column(nullable = false)
    private int position;

    @Column(name = "is_custom", nullable = false, updatable = false)
    private boolean custom;

    @Column(name = "completed_at")
    private Instant completedAt;

    @ElementCollection
    @CollectionTable(name = "task_dependencies", joinColumns = @JoinColumn(name = "task_id"))
    @Column(name = "depends_on_task_id", nullable = false)
    private Set<UUID> dependsOn = new HashSet<>();

    @Version
    private long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Transient
    private boolean persisted;

    protected RoadmapTask() {
    }

    public RoadmapTask(UUID id, UUID roadmapId, UUID phaseId, String title, String description, int effortHours,
            TaskPriority priority, TaskScope scope, String acceptanceCriteriaJson, int position, boolean custom) {
        this.id = id;
        this.roadmapId = roadmapId;
        this.phaseId = phaseId;
        this.title = title;
        this.description = description;
        this.effortHours = effortHours;
        this.priority = priority;
        this.scope = scope;
        this.acceptanceCriteria = acceptanceCriteriaJson;
        this.position = position;
        this.custom = custom;
        this.status = TaskStatus.TODO;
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

    /** DONE records when the task was completed; any other status clears it. */
    public void changeStatus(TaskStatus newStatus, Instant now) {
        if (newStatus == status) {
            return;
        }
        this.status = newStatus;
        this.completedAt = newStatus == TaskStatus.DONE ? now : null;
    }

    public void edit(String title, String description, int effortHours, TaskPriority priority, TaskScope scope,
            String acceptanceCriteriaJson) {
        this.title = title;
        this.description = description;
        this.effortHours = effortHours;
        this.priority = priority;
        this.scope = scope;
        this.acceptanceCriteria = acceptanceCriteriaJson;
    }

    public void moveTo(UUID phaseId, int position) {
        this.phaseId = phaseId;
        this.position = position;
    }

    public void replaceDependencies(Set<UUID> dependencies) {
        this.dependsOn.clear();
        this.dependsOn.addAll(dependencies);
    }

    @Override
    public UUID getId() {
        return id;
    }

    public UUID getRoadmapId() {
        return roadmapId;
    }

    public UUID getPhaseId() {
        return phaseId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public int getEffortHours() {
        return effortHours;
    }

    public TaskPriority getPriority() {
        return priority;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public TaskScope getScope() {
        return scope;
    }

    public String getAcceptanceCriteriaJson() {
        return acceptanceCriteria;
    }

    public int getPosition() {
        return position;
    }

    public boolean isCustom() {
        return custom;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Set<UUID> getDependsOn() {
        return Set.copyOf(dependsOn);
    }

    public long getVersion() {
        return version;
    }
}
