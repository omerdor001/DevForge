package com.devforge.explore.application;

import java.util.List;

import com.devforge.ai.schema.AiDescription;
import com.devforge.explore.domain.ArchitectureLevel;
import com.devforge.explore.domain.ComplexityRating;
import com.devforge.explore.domain.ComponentType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Structured output of the Architecture Challenge prompt. */
@AiDescription("The same project designed at three architecture levels.")
public record ArchitectureOutput(
        @AiDescription("Exactly three levels: JUNIOR, MID and SENIOR, in that order.")
        @NotNull @Size(min = 3, max = 3) List<@NotNull @Valid LevelOutput> levels) {

    public record LevelOutput(
            @NotNull ArchitectureLevel level,
            @AiDescription("Short name of the architecture style, e.g. 'Layered monolith'.") @NotBlank String title,
            @AiDescription("Two to four sentences describing the architecture.") @NotBlank String overview,
            @AiDescription("Diagram nodes. Keys are short and unique within this level.")
            @NotNull @Size(min = 2, max = 12) List<@NotNull @Valid Component> components,
            @AiDescription("Diagram edges between component keys, in the direction of the main call or data flow.")
            @NotNull @Size(min = 1, max = 24) List<@NotNull @Valid Connection> connections,
            @NotNull @Size(min = 1, max = 12) List<@NotNull @Valid TechnologyChoice> technologies,
            @AiDescription("How a typical request or event moves through the system, one step per entry.")
            @NotNull @Size(min = 2, max = 10) List<@NotBlank String> dataFlow,
            @NotNull @Size(min = 1, max = 8) List<@NotBlank String> tradeoffs,
            @NotNull ComplexityRating complexity,
            @AiDescription("What makes this level as complex as it is.") @NotBlank String complexityNotes,
            @AiDescription("What it takes to run in production: deployment, monitoring, on-call, cost.")
            @NotNull @Size(min = 1, max = 8) List<@NotBlank String> operations,
            @AiDescription("When this architecture is the right choice, and when it is overkill or too little.")
            @NotBlank String whenAppropriate) {
    }

    public record Component(
            @NotBlank String key,
            @NotBlank String name,
            @NotNull ComponentType type,
            @AiDescription("What it is responsible for, one sentence.") @NotBlank String responsibility) {
    }

    public record Connection(
            @AiDescription("Key of the source component.") @NotBlank String from,
            @AiDescription("Key of the target component.") @NotBlank String to,
            @AiDescription("A few words, e.g. 'REST', 'publishes events'.") @NotBlank String label) {
    }

    public record TechnologyChoice(@NotBlank String name, @AiDescription("Why it is used here.") @NotBlank String purpose) {
    }
}
