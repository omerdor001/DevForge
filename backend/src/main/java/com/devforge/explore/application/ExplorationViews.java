package com.devforge.explore.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.devforge.explore.application.ExplorationContent.Comparison;
import com.devforge.explore.application.ExplorationContent.StackExperiment;
import com.devforge.explore.domain.ExplorationKind;
import com.devforge.explore.domain.ExplorationStatus;

/** Read models of the explore module. */
public final class ExplorationViews {

    private ExplorationViews() {
    }

    /** An idea the exploration is about; ideas deleted since are left out. */
    public record IdeaRef(UUID id, String title) {
    }

    /** Exactly one of the content fields is set once the exploration succeeded. */
    public record ExplorationView(
            UUID id,
            ExplorationKind kind,
            ExplorationStatus status,
            List<IdeaRef> ideas,
            List<List<String>> requestedStacks,
            @Nullable Comparison comparison,
            @Nullable ArchitectureOutput architecture,
            @Nullable StackExperiment stackExperiment,
            @Nullable String errorCode,
            @Nullable String errorMessage,
            Instant createdAt,
            @Nullable Instant completedAt) {
    }

    public record ExplorationSummaryView(
            UUID id,
            ExplorationKind kind,
            ExplorationStatus status,
            List<IdeaRef> ideas,
            Instant createdAt,
            @Nullable Instant completedAt) {
    }
}
