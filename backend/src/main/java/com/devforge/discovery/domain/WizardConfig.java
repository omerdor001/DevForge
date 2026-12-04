package com.devforge.discovery.domain;

import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.idea.domain.Complexity;
import com.devforge.idea.domain.Difficulty;
import com.devforge.idea.domain.ProjectType;
import com.devforge.profile.domain.ProjectOrientation;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Guided generator configuration. A {@code null} value means "let AI recommend" / skipped.
 */
public record WizardConfig(
        @Nullable Difficulty difficulty,
        @Nullable ProjectDuration duration,
        @Nullable ProjectType projectType,
        @Nullable TechnologyPreference technologyPreference,
        @Nullable Complexity complexity,
        @Nullable TeamSize teamSize,
        @Nullable ProjectOrientation orientation,
        @NotNull Set<@NotNull MustInclude> mustInclude,
        @Nullable @Size(max = 1000) String freeText) {

    public WizardConfig {
        mustInclude = mustInclude == null ? Set.of() : Set.copyOf(mustInclude);
    }
}
