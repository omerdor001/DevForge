package com.devforge.roadmap.domain;

/** Lifecycle of a roadmap generation job. Only SUCCEEDED roadmaps have phases and tasks. */
public enum RoadmapStatus {
    PENDING,
    RUNNING,
    SUCCEEDED,
    FAILED
}
