package com.devforge.explore.api;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import com.devforge.explore.application.ArchitectureOutput;
import com.devforge.explore.application.ExplorationContent.Comparison;
import com.devforge.explore.application.ExplorationContent.StackExperiment;
import com.devforge.explore.application.ExplorationService;
import com.devforge.explore.application.ExplorationViews.ExplorationSummaryView;
import com.devforge.explore.application.ExplorationViews.ExplorationView;
import com.devforge.explore.application.ExplorationViews.IdeaRef;
import com.devforge.explore.domain.CompareCriterion;
import com.devforge.explore.domain.ExplorationKind;
import com.devforge.explore.domain.ExplorationStatus;
import com.devforge.explore.domain.StackCriterion;
import com.devforge.profile.api.ProfileDtos.OptionResponse;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ExploreDtos {

    private ExploreDtos() {
    }

    public record CompareRequest(
            @Schema(description = "Two or three of your ideas.")
            @NotNull @Size(min = ExplorationService.MIN_COMPARE, max = ExplorationService.MAX_COMPARE)
            List<@NotNull UUID> ideaIds) {
    }

    @Schema(description = "Two or three stacks to compare, each a list of technology names. Omit for suggestions.")
    public record StackExperimentRequest(
            @Schema(nullable = true) @Size(max = ExplorationService.MAX_STACKS)
            List<@NotNull @Size(max = ExplorationService.MAX_STACK_TECHNOLOGIES) List<@NotNull String>> stacks) {
    }

    @Schema(description = "One rubric line: what the score means at both ends. Scores are estimates.")
    public record CriterionResponse(String value, String label, String question, String scoreOne, String scoreFive) {
    }

    public record ExploreOptionsResponse(
            List<CriterionResponse> compareCriteria,
            List<CriterionResponse> stackCriteria,
            List<OptionResponse> architectureLevels,
            List<OptionResponse> componentTypes,
            List<OptionResponse> complexities,
            List<OptionResponse> kinds) {

        static List<CriterionResponse> compare() {
            return Arrays.stream(CompareCriterion.values())
                    .map(c -> new CriterionResponse(c.name(), c.label(), c.question(), c.scoreOne(), c.scoreFive()))
                    .toList();
        }

        static List<CriterionResponse> stack() {
            return Arrays.stream(StackCriterion.values())
                    .map(c -> new CriterionResponse(c.name(), c.label(), c.question(), c.scoreOne(), c.scoreFive()))
                    .toList();
        }
    }

    public record IdeaRefResponse(UUID id, String title) {

        static List<IdeaRefResponse> from(List<IdeaRef> refs) {
            return refs.stream().map(r -> new IdeaRefResponse(r.id(), r.title())).toList();
        }
    }

    @Schema(description = "Poll while status is PENDING or RUNNING. Once SUCCEEDED, the field for its kind is set.")
    public record ExplorationResponse(
            UUID id,
            ExplorationKind kind,
            ExplorationStatus status,
            @Schema(description = "The ideas it is about that still exist.") List<IdeaRefResponse> ideas,
            @Schema(description = "Stack experiments: the stacks the user asked for (empty = suggestions).")
            List<List<String>> requestedStacks,
            @Schema(nullable = true) Comparison comparison,
            @Schema(nullable = true) ArchitectureOutput architecture,
            @Schema(nullable = true) StackExperiment stackExperiment,
            @Schema(nullable = true) String errorCode,
            @Schema(nullable = true) String errorMessage,
            Instant createdAt,
            @Schema(nullable = true) Instant completedAt) {

        static ExplorationResponse from(ExplorationView v) {
            return new ExplorationResponse(v.id(), v.kind(), v.status(), IdeaRefResponse.from(v.ideas()),
                    v.requestedStacks(), v.comparison(), v.architecture(), v.stackExperiment(), v.errorCode(),
                    v.errorMessage(), v.createdAt(), v.completedAt());
        }
    }

    public record ExplorationSummaryResponse(
            UUID id,
            ExplorationKind kind,
            ExplorationStatus status,
            List<IdeaRefResponse> ideas,
            Instant createdAt,
            @Schema(nullable = true) Instant completedAt) {

        static ExplorationSummaryResponse from(ExplorationSummaryView v) {
            return new ExplorationSummaryResponse(v.id(), v.kind(), v.status(), IdeaRefResponse.from(v.ideas()),
                    v.createdAt(), v.completedAt());
        }
    }
}
