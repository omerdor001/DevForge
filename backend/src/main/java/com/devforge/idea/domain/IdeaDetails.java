package com.devforge.idea.domain;

import java.util.List;

/**
 * Narrative sections of an idea, stored as one JSONB document ({@code project_ideas.details}).
 * They are only displayed, never filtered on, so a document avoids a dozen join tables.
 * Bump {@link #SCHEMA_VERSION} when the shape changes and keep readers tolerant of old versions.
 */
public record IdeaDetails(
        String problemStatement,
        String targetAudience,
        String realWorldUseCase,
        String architectureOverview,
        String databaseRecommendations,
        List<Integration> integrations,
        List<Alternative> alternatives,
        List<String> difficultyRationale,
        List<String> learningOutcomes,
        List<String> challenges,
        List<String> futureImprovements) {

    public static final int SCHEMA_VERSION = 1;

    public record Integration(String name, String purpose) {
    }

    public record Alternative(String name, String replaces, String tradeoff) {
    }
}
