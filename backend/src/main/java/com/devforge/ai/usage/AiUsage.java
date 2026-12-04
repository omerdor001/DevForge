package com.devforge.ai.usage;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One provider call: who, what, which prompt/model, tokens, estimated cost and outcome. */
@Entity
@Table(name = "ai_usage")
public class AiUsage {

    public enum Outcome { SUCCESS, INVALID_OUTPUT, REFUSED, TRUNCATED, PROVIDER_ERROR }

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 40)
    private String operation;

    @Column(nullable = false, length = 20)
    private String provider;

    @Column(nullable = false, length = 60)
    private String model;

    @Column(name = "prompt_id", nullable = false, length = 60)
    private String promptId;

    @Column(name = "prompt_version", nullable = false)
    private int promptVersion;

    @Column(name = "input_tokens", nullable = false)
    private int inputTokens;

    @Column(name = "output_tokens", nullable = false)
    private int outputTokens;

    @Column(name = "estimated_cost_usd", nullable = false, precision = 12, scale = 6)
    private BigDecimal estimatedCostUsd;

    @Column(name = "latency_ms", nullable = false)
    private long latencyMs;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Outcome outcome;

    @Column(name = "reference_id")
    private UUID referenceId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AiUsage() {
    }

    public AiUsage(UUID userId, String operation, String provider, String model, String promptId, int promptVersion,
            int inputTokens, int outputTokens, BigDecimal estimatedCostUsd, long latencyMs, Outcome outcome,
            UUID referenceId, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.operation = operation;
        this.provider = provider;
        this.model = model;
        this.promptId = promptId;
        this.promptVersion = promptVersion;
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
        this.estimatedCostUsd = estimatedCostUsd;
        this.latencyMs = latencyMs;
        this.outcome = outcome;
        this.referenceId = referenceId;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }
}
