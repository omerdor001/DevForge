package com.devforge.idea.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.common.domain.ProjectStatus;
import com.devforge.idea.domain.Complexity;
import com.devforge.idea.domain.Difficulty;
import com.devforge.idea.domain.IdeaDetails;
import com.devforge.idea.domain.IdeaFeature;
import com.devforge.idea.domain.ProjectType;
import com.devforge.idea.domain.TechRole;
import com.devforge.profile.application.ProfileViews.TechnologyView;

/** Commands and read models of the idea module. */
public final class IdeaViews {

    private IdeaViews() {
    }

    /** A technology in a new idea's stack, as named by the AI. */
    public record NewTechnology(String name, TechRole role, String reason) {
    }

    /** A validated idea ready to persist; text is sanitised and truncated by {@link IdeaService}. */
    public record NewIdea(
            int rank,
            String title,
            String summary,
            Difficulty difficulty,
            ProjectDuration duration,
            int estimatedHours,
            ProjectType projectType,
            String category,
            Complexity complexity,
            String matchExplanation,
            IdeaDetails details,
            List<IdeaFeature> features,
            List<NewTechnology> stack) {
    }

    public record IdeaTechnologyView(TechnologyView technology, TechRole role, String reason) {
    }

    public record IdeaSummaryView(
            UUID id,
            int rank,
            String title,
            String summary,
            Difficulty difficulty,
            ProjectDuration duration,
            int estimatedHours,
            ProjectType projectType,
            String category,
            Complexity complexity,
            String matchExplanation,
            List<String> mainTechnologies,
            Instant createdAt,
            @Nullable SavedState saved) {
    }

    /** The user's library entry for an idea; {@code null} on a summary when the idea is not saved. */
    public record SavedState(ProjectStatus status, boolean favorite, long version) {
    }

    public record IdeaDetailView(
            IdeaSummaryView summary,
            UUID discoveryRequestId,
            UUID parentIdeaId,
            List<IdeaFeature> features,
            List<IdeaTechnologyView> technologies,
            IdeaDetails details) {
    }
}
