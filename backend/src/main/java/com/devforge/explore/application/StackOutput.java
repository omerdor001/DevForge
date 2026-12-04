package com.devforge.explore.application;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.devforge.ai.schema.AiDescription;
import com.devforge.explore.domain.StackCriterion;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Structured output of the Tech Stack Experimenter prompt. */
@AiDescription("The same project built with two or three technology stacks, compared on trade-offs.")
public record StackOutput(
        @NotNull @Size(min = 2, max = 3) List<@NotNull @Valid StackOption> stacks,
        @AiDescription("The trade-offs between the stacks in two to four sentences. Do not declare a universal winner.")
        @NotBlank String verdict,
        @AiDescription("Key of the stack that best fits this developer's skills and goals for this project, "
                + "or null if it is a genuine tie.")
        @Schema(nullable = true) @Nullable String bestFitKey) {

    public record StackOption(
            @AiDescription("Short unique key: S1, S2 or S3, in the order of the stacks.") @NotBlank String key,
            @AiDescription("Short name, e.g. 'Java + Spring Boot + PostgreSQL'.") @NotBlank String name,
            @AiDescription("One technology per entry.") @NotNull @Size(min = 1, max = 10) List<@NotBlank String> technologies,
            @AiDescription("How the project would be built with this stack, two or three sentences.")
            @NotBlank String summary,
            @AiDescription("One rating per criterion, every criterion exactly once.")
            @NotNull @Size(min = 1, max = 10) List<@NotNull @Valid StackScore> ratings,
            @AiDescription("How it fits this developer's existing skills and learning goals.") @NotBlank String fitForYou,
            @NotNull @Size(min = 1, max = 6) List<@NotBlank String> pros,
            @NotNull @Size(min = 1, max = 6) List<@NotBlank String> cons) {
    }

    public record StackScore(
            @NotNull StackCriterion criterion,
            @AiDescription("1-5 against the rubric for this criterion.") @NotNull @Min(1) @Max(5) Integer score,
            @AiDescription("One or two sentences explaining the score for this stack and project.")
            @NotBlank String rationale) {
    }
}
