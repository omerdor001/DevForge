package com.devforge.discovery.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.devforge.discovery.domain.DiscoveryMode;
import com.devforge.discovery.domain.DiscoveryStatus;

/** A compact history entry: inputs, outcome and the titles of the ideas it produced. */
public record DiscoveryHistoryItem(
        UUID id,
        DiscoveryMode mode,
        DiscoveryStatus status,
        @Nullable UUID parentId,
        @Nullable UUID parentIdeaId,
        @Nullable String parentIdeaTitle,
        @Nullable String query,
        @Nullable String refinement,
        int ideaCount,
        List<String> ideaTitles,
        Instant createdAt,
        @Nullable Instant completedAt) {
}
