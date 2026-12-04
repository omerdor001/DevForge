package com.devforge.discovery.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.discovery.application.DiscoveryOutput.Interpretation;
import com.devforge.discovery.application.DiscoveryHistoryItem;
import com.devforge.discovery.application.DiscoveryView;
import com.devforge.discovery.domain.DiscoveryMode;
import com.devforge.discovery.domain.DiscoveryStatus;
import com.devforge.discovery.domain.SearchFilters;
import com.devforge.discovery.domain.WizardConfig;
import com.devforge.idea.api.IdeaDtos.IdeaSummaryResponse;
import com.devforge.idea.domain.Difficulty;
import com.devforge.idea.domain.ProjectType;
import com.devforge.profile.api.ProfileDtos.OptionResponse;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class DiscoveryDtos {

    private DiscoveryDtos() {
    }

    public record SearchRequest(
            @NotBlank @Size(max = 1000) String query,
            @Schema(description = "Optional; refines the query rather than replacing it.") @Valid SearchFilters filters) {
    }

    public record RefineRequest(
            @NotBlank @Size(max = 500) String instruction,
            @Schema(description = "Optional new filters (search requests only).") @Valid SearchFilters filters) {
    }

    public record InterpretationResponse(
            String category,
            @Schema(nullable = true) Difficulty difficulty,
            List<String> technologies,
            @Schema(nullable = true) ProjectDuration duration,
            List<String> learningObjectives,
            @Schema(nullable = true) ProjectType projectType,
            String domain,
            List<String> constraints) {

        static InterpretationResponse from(Interpretation i) {
            return new InterpretationResponse(i.category(), i.difficulty(), i.technologies(), i.duration(),
                    i.learningObjectives(), i.projectType(), i.domain(), i.constraints());
        }
    }

    @Schema(description = "A search, generation, surprise or refinement. Poll until status is SUCCEEDED or FAILED.")
    public record DiscoveryRequestResponse(
            UUID id,
            DiscoveryMode mode,
            DiscoveryStatus status,
            @Schema(nullable = true, description = "The request this one refines.") UUID parentId,
            @Schema(nullable = true, description = "For VARIANT requests: the idea being varied.") UUID parentIdeaId,
            @Schema(nullable = true, description = "Search text, or the instruction of a VARIANT request.")
            String query,
            @Schema(nullable = true) String refinement,
            @Schema(nullable = true) SearchFilters filters,
            @Schema(nullable = true) WizardConfig wizardConfig,
            @Schema(nullable = true) InterpretationResponse interpretation,
            List<String> assumptions,
            @Schema(description = "Ranked ideas; empty until the request succeeded.") List<IdeaSummaryResponse> ideas,
            @Schema(nullable = true) String errorCode,
            @Schema(nullable = true) String errorMessage,
            Instant createdAt,
            @Schema(nullable = true) Instant completedAt) {

        public static DiscoveryRequestResponse from(DiscoveryView v) {
            return new DiscoveryRequestResponse(v.id(), v.mode(), v.status(), v.parentId(), v.parentIdeaId(),
                    v.query(),
                    v.refinement(), v.filters(), v.wizardConfig(),
                    v.interpretation() == null ? null : InterpretationResponse.from(v.interpretation()),
                    v.assumptions(), v.ideas().stream().map(IdeaSummaryResponse::from).toList(),
                    v.errorCode(), v.errorMessage(), v.createdAt(), v.completedAt());
        }
    }

    public record VariantRequest(
            @Schema(nullable = true, description = "Optional direction, e.g. \"Make it a CLI\".")
            @Size(max = 500) String instruction) {
    }

    @Schema(description = "A past search or generation, as listed in the history.")
    public record DiscoveryHistoryItemResponse(
            UUID id,
            DiscoveryMode mode,
            DiscoveryStatus status,
            @Schema(nullable = true) UUID parentId,
            @Schema(nullable = true) UUID parentIdeaId,
            @Schema(nullable = true, description = "Title of the varied idea (VARIANT), if it still exists.")
            String parentIdeaTitle,
            @Schema(nullable = true) String query,
            @Schema(nullable = true) String refinement,
            int ideaCount,
            @Schema(description = "Titles of the resulting ideas, best first (at most five).") List<String> ideaTitles,
            Instant createdAt,
            @Schema(nullable = true) Instant completedAt) {

        static DiscoveryHistoryItemResponse from(DiscoveryHistoryItem v) {
            return new DiscoveryHistoryItemResponse(v.id(), v.mode(), v.status(), v.parentId(), v.parentIdeaId(),
                    v.parentIdeaTitle(), v.query(), v.refinement(), v.ideaCount(), v.ideaTitles(), v.createdAt(),
                    v.completedAt());
        }
    }

    public record DiscoveryOptionsResponse(
            List<OptionResponse> difficulties,
            List<OptionResponse> durations,
            List<OptionResponse> projectTypes,
            List<OptionResponse> complexities,
            List<OptionResponse> technologyPreferences,
            List<OptionResponse> teamSizes,
            List<OptionResponse> orientations,
            List<OptionResponse> mustInclude,
            @Schema(description = "Clickable example searches.") List<String> exampleQueries) {
    }
}
