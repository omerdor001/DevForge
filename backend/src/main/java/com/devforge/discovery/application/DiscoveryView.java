package com.devforge.discovery.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.devforge.discovery.application.DiscoveryOutput.Interpretation;
import com.devforge.discovery.domain.DiscoveryMode;
import com.devforge.discovery.domain.DiscoveryStatus;
import com.devforge.discovery.domain.SearchFilters;
import com.devforge.discovery.domain.WizardConfig;
import com.devforge.idea.application.IdeaViews.IdeaSummaryView;

/** A discovery request with its inputs, status and (when finished) results. */
public record DiscoveryView(
        UUID id,
        DiscoveryMode mode,
        DiscoveryStatus status,
        @Nullable UUID parentId,
        @Nullable UUID parentIdeaId,
        @Nullable String query,
        @Nullable String refinement,
        @Nullable SearchFilters filters,
        @Nullable WizardConfig wizardConfig,
        @Nullable Interpretation interpretation,
        List<String> assumptions,
        List<IdeaSummaryView> ideas,
        @Nullable String errorCode,
        @Nullable String errorMessage,
        Instant createdAt,
        @Nullable Instant completedAt) {
}
