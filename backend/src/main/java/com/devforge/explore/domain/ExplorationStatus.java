package com.devforge.explore.domain;

/** Lifecycle of an exploration job. Only SUCCEEDED explorations have content. */
public enum ExplorationStatus {
    PENDING,
    RUNNING,
    SUCCEEDED,
    FAILED
}
