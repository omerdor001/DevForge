package com.devforge.explore.application;

import java.util.List;

import com.devforge.ai.schema.AiDescription;
import com.devforge.explore.domain.CompareCriterion;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Structured output of the comparison prompt. */
@AiDescription("A rubric-based comparison of two or three project ideas for one developer.")
public record CompareOutput(
        @NotNull @Size(min = 2, max = 3) List<@NotNull @Valid IdeaAssessment> ideas,
        @NotNull @Valid Recommendation recommendation,
        @AiDescription("Limits of this comparison, e.g. what the scores cannot know. One sentence each.")
        @NotNull @Size(max = 6) List<@NotBlank String> caveats) {

    public record IdeaAssessment(
            @AiDescription("The idea's key as given in the request (A, B or C).") @NotBlank String key,
            @AiDescription("One rating per criterion, every criterion exactly once.")
            @NotNull @Size(min = 1, max = 10) List<@NotNull @Valid CriterionScore> ratings,
            @NotNull @Size(min = 1, max = 5) List<@NotBlank String> strengths,
            @NotNull @Size(min = 1, max = 5) List<@NotBlank String> weaknesses) {
    }

    public record CriterionScore(
            @NotNull CompareCriterion criterion,
            @AiDescription("1-5 against the rubric for this criterion.") @NotNull @Min(1) @Max(5) Integer score,
            @AiDescription("One or two sentences explaining the score for this idea.") @NotBlank String rationale) {
    }

    public record Recommendation(
            @AiDescription("Key of the idea that best matches the developer's goals.") @NotBlank String key,
            @AiDescription("Why it fits this developer best, referring to their goals and the ratings.")
            @NotBlank String reasoning,
            @AiDescription("When one of the other ideas would be the better choice instead.")
            @NotBlank String alternatives) {
    }
}
