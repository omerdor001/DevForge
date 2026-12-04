package com.devforge.idea.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.common.domain.ProjectStatus;
import com.devforge.idea.application.IdeaViews.IdeaDetailView;
import com.devforge.idea.application.IdeaViews.IdeaSummaryView;
import com.devforge.idea.application.IdeaViews.SavedState;
import com.devforge.idea.domain.Complexity;
import com.devforge.idea.domain.Difficulty;
import com.devforge.idea.domain.IdeaDetails;
import com.devforge.idea.domain.ProjectType;
import com.devforge.idea.domain.TechRole;
import com.devforge.profile.api.ProfileDtos.TechnologyResponse;
import com.devforge.profile.application.ProfileViews.TechnologyView;

import io.swagger.v3.oas.annotations.media.Schema;

public final class IdeaDtos {

    private IdeaDtos() {
    }

    public record IdeaSummaryResponse(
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
            @Schema(description = "Why this idea matches the request and the developer.") String matchExplanation,
            @Schema(description = "Up to six key technologies, language first.") List<String> mainTechnologies,
            Instant createdAt,
            @Schema(nullable = true, description = "The library entry; null when the idea is not saved.")
            SavedStateResponse saved) {

        public static IdeaSummaryResponse from(IdeaSummaryView v) {
            return new IdeaSummaryResponse(v.id(), v.rank(), v.title(), v.summary(), v.difficulty(), v.duration(),
                    v.estimatedHours(), v.projectType(), v.category(), v.complexity(), v.matchExplanation(),
                    v.mainTechnologies(), v.createdAt(),
                    v.saved() == null ? null : SavedStateResponse.from(v.saved()));
        }
    }

    public record SavedStateResponse(
            ProjectStatus status,
            boolean favorite,
            @Schema(description = "Send back on PATCH /saved-projects/{ideaId} (optimistic locking).") long version) {

        public static SavedStateResponse from(SavedState s) {
            return new SavedStateResponse(s.status(), s.favorite(), s.version());
        }
    }

    public record IdeaFeatureResponse(String title, String description, boolean mvp) {
    }

    public record IdeaTechnologyResponse(TechnologyResponse technology, TechRole role, String reason) {
    }

    public record IntegrationResponse(String name, String purpose) {
    }

    public record AlternativeResponse(String name, String replaces, String tradeoff) {
    }

    public record IdeaDetailsResponse(
            String problemStatement,
            String targetAudience,
            String realWorldUseCase,
            String architectureOverview,
            String databaseRecommendations,
            List<IntegrationResponse> integrations,
            List<AlternativeResponse> alternatives,
            List<String> difficultyRationale,
            List<String> learningOutcomes,
            List<String> challenges,
            List<String> futureImprovements) {

        static IdeaDetailsResponse from(IdeaDetails d) {
            return new IdeaDetailsResponse(d.problemStatement(), d.targetAudience(), d.realWorldUseCase(),
                    d.architectureOverview(), d.databaseRecommendations(),
                    d.integrations().stream().map(i -> new IntegrationResponse(i.name(), i.purpose())).toList(),
                    d.alternatives().stream()
                            .map(a -> new AlternativeResponse(a.name(), a.replaces(), a.tradeoff()))
                            .toList(),
                    d.difficultyRationale(), d.learningOutcomes(), d.challenges(), d.futureImprovements());
        }
    }

    public record IdeaDetailResponse(
            IdeaSummaryResponse summary,
            @Schema(nullable = true) UUID discoveryRequestId,
            @Schema(nullable = true) UUID parentIdeaId,
            List<IdeaFeatureResponse> features,
            List<IdeaTechnologyResponse> technologies,
            IdeaDetailsResponse details) {

        static IdeaDetailResponse from(IdeaDetailView v) {
            return new IdeaDetailResponse(
                    IdeaSummaryResponse.from(v.summary()),
                    v.discoveryRequestId(),
                    v.parentIdeaId(),
                    v.features().stream().map(f -> new IdeaFeatureResponse(f.title(), f.description(), f.mvp()))
                            .toList(),
                    v.technologies().stream()
                            .map(t -> new IdeaTechnologyResponse(technology(t.technology()), t.role(), t.reason()))
                            .toList(),
                    IdeaDetailsResponse.from(v.details()));
        }

        private static TechnologyResponse technology(TechnologyView t) {
            return new TechnologyResponse(t.id(), t.name(), t.slug(), t.category(), t.curated());
        }
    }
}
