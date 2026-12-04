package com.devforge.roadmap.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.devforge.ai.prompt.PromptRegistry;
import com.devforge.ai.provider.ChatMessage;
import com.devforge.common.domain.ProjectDuration;
import com.devforge.idea.application.IdeaViews.IdeaDetailView;
import com.devforge.idea.domain.IdeaFeature;
import com.devforge.roadmap.domain.RoadmapBudget;

/** Renders roadmap prompts (family {@code roadmap}). */
@Component
public class RoadmapPromptBuilder {

    public static final String FAMILY = "roadmap";
    private static final int MAX_ARCHITECTURE = 1500;
    private static final String NO_PROFILE =
            "No profile provided. Assume an intermediate developer and state that assumption.";

    private final PromptRegistry registry;
    private final int version;

    public RoadmapPromptBuilder(PromptRegistry registry,
            @Value("${devforge.ai.prompt-versions.roadmap:1}") int version) {
        this.registry = registry;
        this.version = version;
        for (String part : List.of("system", "generate", "refine")) {
            if (!registry.has(FAMILY, version, part)) {
                throw new IllegalStateException("Missing prompt template " + FAMILY + "/v" + version + "." + part);
            }
        }
    }

    public int version() {
        return version;
    }

    /** A task of the roadmap being refined, as shown to the model. */
    public record PreviousTask(String phase, String title, String status, String scope) {
    }

    public record PromptInput(
            IdeaDetailView idea,
            ProjectDuration timeframe,
            int hoursPerWeek,
            @Nullable String refinement,
            List<PreviousTask> previousTasks,
            @Nullable String profileSummary) {
    }

    public record Prompt(String part, List<ChatMessage> messages) {
    }

    public Prompt build(PromptInput input) {
        String profile = input.profileSummary() == null || input.profileSummary().isBlank()
                ? NO_PROFILE : input.profileSummary();
        String part = input.refinement() == null ? "generate" : "refine";
        Map<String, String> variables = input.refinement() == null
                ? Map.of("idea", renderIdea(input.idea()), "budget", renderBudget(input), "profile", profile)
                : Map.of("idea", renderIdea(input.idea()), "budget", renderBudget(input), "profile", profile,
                        "previous", renderPrevious(input.previousTasks()), "instruction", input.refinement());
        return new Prompt(part, List.of(
                ChatMessage.system(registry.render(FAMILY, version, "system", Map.of())),
                ChatMessage.user(registry.render(FAMILY, version, part, variables))));
    }

    static String renderBudget(PromptInput input) {
        int budget = RoadmapBudget.hours(input.timeframe(), input.hoursPerWeek());
        String availability = input.timeframe() == ProjectDuration.WEEKEND
                ? "- Timeframe: " + input.timeframe().label() + " (about two full days)"
                : "- Timeframe: " + input.timeframe().label() + " at about " + input.hoursPerWeek() + " hours per week";
        return availability + "\n- Total budget: " + budget + " hours"
                + "\n- MVP tasks must add up to at most " + RoadmapBudget.maxMvpHours(budget) + " hours";
    }

    static String renderIdea(IdeaDetailView idea) {
        var s = idea.summary();
        List<String> lines = new ArrayList<>();
        lines.add("- Title: " + s.title());
        lines.add("- Summary: " + s.summary());
        lines.add("- Difficulty: " + s.difficulty().label());
        lines.add("- Problem: " + idea.details().problemStatement());
        lines.add("- Audience: " + idea.details().targetAudience());
        lines.add("- MVP features: " + idea.features().stream()
                .filter(IdeaFeature::mvp)
                .map(f -> f.title() + " (" + f.description() + ")")
                .collect(Collectors.joining("; ")));
        List<String> later = idea.features().stream().filter(f -> !f.mvp()).map(IdeaFeature::title).toList();
        if (!later.isEmpty()) {
            lines.add("- Later features: " + String.join(", ", later));
        }
        lines.add("- Stack: " + idea.technologies().stream()
                .map(t -> t.technology().name() + " (" + t.role().name().toLowerCase(Locale.ROOT) + ")")
                .collect(Collectors.joining(", ")));
        String architecture = idea.details().architectureOverview();
        if (architecture.length() > MAX_ARCHITECTURE) {
            architecture = architecture.substring(0, MAX_ARCHITECTURE) + "…";
        }
        lines.add("- Architecture: " + architecture);
        return String.join("\n", lines);
    }

    static String renderPrevious(List<PreviousTask> tasks) {
        if (tasks.isEmpty()) {
            return "- (none)";
        }
        return tasks.stream()
                .map(t -> "- [" + t.status() + "] " + t.phase() + ": " + t.title() + " (" + t.scope() + ")")
                .collect(Collectors.joining("\n"));
    }
}
