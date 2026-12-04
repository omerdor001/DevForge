package com.devforge.roadmap.application;

import java.util.List;

import com.devforge.ai.schema.AiDescription;
import com.devforge.roadmap.domain.RoadmapPhaseType;
import com.devforge.roadmap.domain.TaskPriority;
import com.devforge.roadmap.domain.TaskScope;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Structured output of the roadmap prompt. Cross-field rules (all phases present, dependencies
 * resolve, no cycles, MVP effort within budget) are checked by {@link RoadmapOutputValidator}.
 */
@AiDescription("A phased, realistic implementation roadmap for one project.")
public record RoadmapOutput(
        @AiDescription("Two to four sentences: the overall approach and what the MVP delivers.")
        @NotBlank String summary,
        @AiDescription("Assumptions you made, one short sentence each.")
        @NotNull @Size(max = 10) List<@NotBlank String> assumptions,
        @AiDescription("Exactly five phases, one of each: PLANNING, DESIGN, DEVELOPMENT, TESTING, DEPLOYMENT.")
        @NotNull @Size(min = 5, max = 5) List<@NotNull @Valid PhaseOutput> phases) {

    public record PhaseOutput(
            @NotNull RoadmapPhaseType phase,
            @AiDescription("One or two sentences on the goal of this phase for this project.") @NotBlank String summary,
            @AiDescription("Tasks in the order they should be done.")
            @NotNull @Size(min = 1, max = 15) List<@NotNull @Valid TaskOutput> tasks) {
    }

    public record TaskOutput(
            @AiDescription("Unique short key such as 'DEV-3', referenced by dependsOn.") @NotBlank String key,
            @AiDescription("Specific, actionable title, max 100 characters.") @NotBlank String title,
            @AiDescription("What to do and why, specific to this project. Plain text.") @NotBlank String description,
            @AiDescription("Realistic effort in hours for one developer.")
            @NotNull @Min(1) @Max(80) Integer effortHours,
            @NotNull TaskPriority priority,
            @AiDescription("MVP if needed for the minimum viable product, otherwise OPTIONAL.") @NotNull TaskScope scope,
            @AiDescription("Keys of tasks that must be finished first. Empty if none.")
            @NotNull @Size(max = 6) List<@NotBlank String> dependsOn,
            @AiDescription("Verifiable conditions for done, where useful. Empty if not useful.")
            @NotNull @Size(max = 6) List<@NotBlank String> acceptanceCriteria) {
    }
}
