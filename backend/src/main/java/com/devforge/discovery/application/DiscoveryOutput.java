package com.devforge.discovery.application;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.devforge.ai.schema.AiDescription;
import com.devforge.common.domain.ProjectDuration;
import com.devforge.idea.domain.Complexity;
import com.devforge.idea.domain.Difficulty;
import com.devforge.idea.domain.ProjectType;
import com.devforge.idea.domain.TechRole;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Structured output of every discovery prompt. The JSON Schema sent to the model is generated
 * from these records; bean-validation annotations are checked after parsing. Overlong text is
 * truncated on persistence rather than rejected, so only structural problems trigger a repair.
 */
@AiDescription("Interpretation of the request plus the proposed project ideas.")
public record DiscoveryOutput(
        @NotNull @Valid Interpretation interpretation,
        @AiDescription("Assumptions you made because information was missing, one short sentence each.")
        @NotNull @Size(max = 10) List<@NotBlank String> assumptions,
        @NotNull @Size(min = 3, max = 5) List<@NotNull @Valid IdeaOutput> ideas) {

    public record Interpretation(
            @AiDescription("Main project category, e.g. 'Developer tooling' or 'Home automation'.")
            @NotBlank String category,
            @Nullable Difficulty difficulty,
            @AiDescription("Technologies requested or implied by the request.")
            @NotNull List<@NotBlank String> technologies,
            @Nullable ProjectDuration duration,
            @NotNull List<@NotBlank String> learningObjectives,
            @Nullable ProjectType projectType,
            @AiDescription("Target audience or problem domain.") @NotBlank String domain,
            @AiDescription("Other constraints stated in the request.") @NotNull List<@NotBlank String> constraints) {
    }

    public record IdeaOutput(
            @AiDescription("Specific product-style name, max 60 characters.") @NotBlank String title,
            @AiDescription("One or two sentence pitch.") @NotBlank String summary,
            @NotBlank String problemStatement,
            @NotBlank String targetAudience,
            @AiDescription("A concrete scenario of someone using it.") @NotBlank String realWorldUseCase,
            @AiDescription("Features in priority order; mark the minimum viable product ones.")
            @NotNull @Size(min = 3, max = 12) List<@NotNull @Valid FeatureOutput> features,
            @AiDescription("Recommended stack, 3-12 entries.")
            @NotNull @Size(min = 2, max = 15) List<@NotNull @Valid StackItem> stack,
            @AiDescription("Alternative technology choices where useful.")
            @NotNull @Size(max = 8) List<@NotNull @Valid AlternativeOutput> alternatives,
            @AiDescription("Components, how they interact and why this architecture fits; plain text.")
            @NotBlank String architectureOverview,
            @NotBlank String databaseRecommendations,
            @NotNull @Size(max = 10) List<@NotNull @Valid IntegrationOutput> integrations,
            @NotNull ProjectDuration estimatedDuration,
            @AiDescription("Realistic total effort in hours for the stated team.")
            @NotNull @Min(4) @Max(3000) Integer estimatedHours,
            @NotNull Difficulty difficulty,
            @AiDescription("Concrete requirements that place the idea at its difficulty level.")
            @NotNull @Size(min = 1, max = 8) List<@NotBlank String> difficultyRationale,
            @NotNull ProjectType projectType,
            @AiDescription("Short category label, e.g. 'Observability'.") @NotBlank String category,
            @NotNull Complexity complexity,
            @NotNull @Size(min = 2, max = 10) List<@NotBlank String> learningOutcomes,
            @NotNull @Size(min = 1, max = 10) List<@NotBlank String> challenges,
            @NotNull @Size(min = 1, max = 10) List<@NotBlank String> futureImprovements,
            @AiDescription("Why this idea fits this request and developer, specifically.")
            @NotBlank String matchExplanation,
            @AiDescription("1 = best match. Unique across ideas.") @NotNull @Min(1) @Max(5) Integer relevanceRank) {
    }

    public record FeatureOutput(@NotBlank String title, @NotBlank String description, boolean mvp) {
    }

    public record StackItem(
            @AiDescription("Technology name only, e.g. 'PostgreSQL', not a sentence.") @NotBlank String name,
            @NotNull TechRole role,
            @AiDescription("Why it is a good fit here.") @NotBlank String reason) {
    }

    public record AlternativeOutput(
            @NotBlank String name,
            @AiDescription("Which recommended technology it could replace.") @NotBlank String replaces,
            @NotBlank String tradeoff) {
    }

    public record IntegrationOutput(@NotBlank String name, @NotBlank String purpose) {
    }
}
