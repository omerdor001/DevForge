package com.devforge.discovery.domain;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.idea.domain.Difficulty;
import com.devforge.idea.domain.ProjectType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Optional refinements of a free-text search. Every field may be empty; set values are passed to
 * the model as requirements.
 */
public record SearchFilters(
        @Nullable Difficulty difficulty,
        @NotNull @Size(max = 10) List<@NotBlank @Size(max = 40) String> technologies,
        @Nullable @Size(max = 80) String category,
        @Nullable ProjectDuration duration,
        @Nullable ProjectType projectType,
        boolean aiRequired,
        boolean externalApisRequired,
        boolean portfolioOriented,
        boolean realWorldProduct,
        @Nullable TeamSize teamSize) {

    public static SearchFilters none() {
        return new SearchFilters(null, List.of(), null, null, null, false, false, false, false, null);
    }

    public SearchFilters {
        technologies = technologies == null ? List.of() : List.copyOf(technologies);
    }
}
