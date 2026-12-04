package com.devforge.roadmap.domain;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "roadmap_phases")
public class RoadmapPhase implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "roadmap_id", nullable = false, updatable = false)
    private UUID roadmapId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private RoadmapPhaseType phase;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false, length = 1000)
    private String summary;

    @Transient
    private boolean persisted;

    protected RoadmapPhase() {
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

    public RoadmapPhase(UUID roadmapId, RoadmapPhaseType phase, String summary) {
        this.id = UUID.randomUUID();
        this.roadmapId = roadmapId;
        this.phase = phase;
        this.position = phase.ordinal();
        this.summary = summary;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public UUID getRoadmapId() {
        return roadmapId;
    }

    public RoadmapPhaseType getPhase() {
        return phase;
    }

    public int getPosition() {
        return position;
    }

    public String getSummary() {
        return summary;
    }
}
