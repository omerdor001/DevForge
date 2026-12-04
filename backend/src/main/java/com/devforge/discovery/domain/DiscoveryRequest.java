package com.devforge.discovery.domain;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * A search, generation, surprise or refinement, and the asynchronous job that answers it.
 * Inputs are kept verbatim (JSON) so the user can revisit and refine previous requests.
 */
@Entity
@Table(name = "discovery_requests")
public class DiscoveryRequest {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private DiscoveryMode mode;

    @Column(name = "parent_id", updatable = false)
    private UUID parentId;

    @Column(name = "parent_idea_id", updatable = false)
    private UUID parentIdeaId;

    @Column(name = "query_text", length = 1000, updatable = false)
    private String queryText;

    @Column(name = "refinement_text", length = 500, updatable = false)
    private String refinementText;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", updatable = false)
    private String filters;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "wizard_config", columnDefinition = "jsonb", updatable = false)
    private String wizardConfig;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String interpretation;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String assumptions;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DiscoveryStatus status;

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

    protected DiscoveryRequest() {
    }

    public DiscoveryRequest(UUID userId, DiscoveryMode mode, UUID parentId, UUID parentIdeaId, String queryText,
            String refinementText, String filtersJson, String wizardConfigJson) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.mode = mode;
        this.parentId = parentId;
        this.parentIdeaId = parentIdeaId;
        this.queryText = queryText;
        this.refinementText = refinementText;
        this.filters = filtersJson;
        this.wizardConfig = wizardConfigJson;
        this.status = DiscoveryStatus.PENDING;
    }

    public void start(String promptId, int promptVersion) {
        this.status = DiscoveryStatus.RUNNING;
        this.promptId = promptId;
        this.promptVersion = promptVersion;
    }

    public void succeed(String interpretationJson, String assumptionsJson, String model, Instant now) {
        this.status = DiscoveryStatus.SUCCEEDED;
        this.interpretation = interpretationJson;
        this.assumptions = assumptionsJson;
        this.model = model;
        this.completedAt = now;
    }

    public void fail(String errorCode, Instant now) {
        this.status = DiscoveryStatus.FAILED;
        this.errorCode = errorCode;
        this.completedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public DiscoveryMode getMode() {
        return mode;
    }

    public UUID getParentId() {
        return parentId;
    }

    public UUID getParentIdeaId() {
        return parentIdeaId;
    }

    public String getQueryText() {
        return queryText;
    }

    public String getRefinementText() {
        return refinementText;
    }

    public String getFiltersJson() {
        return filters;
    }

    public String getWizardConfigJson() {
        return wizardConfig;
    }

    public String getInterpretationJson() {
        return interpretation;
    }

    public String getAssumptionsJson() {
        return assumptions;
    }

    public DiscoveryStatus getStatus() {
        return status;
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
