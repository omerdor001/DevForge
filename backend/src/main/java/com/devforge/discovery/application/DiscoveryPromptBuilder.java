package com.devforge.discovery.application;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.devforge.ai.prompt.PromptRegistry;
import com.devforge.ai.provider.ChatMessage;
import com.devforge.common.domain.Labeled;
import com.devforge.discovery.application.DiscoveryOutputValidator.Expectations;
import com.devforge.discovery.domain.DiscoveryMode;
import com.devforge.discovery.domain.MustInclude;
import com.devforge.discovery.domain.SearchFilters;
import com.devforge.discovery.domain.WizardConfig;
import com.devforge.idea.application.IdeaViews.IdeaDetailView;
import com.devforge.idea.application.IdeaViews.IdeaSummaryView;
import com.devforge.idea.domain.IdeaFeature;

/** Renders discovery prompts (family {@code discovery}) from a request and its context. */
@Component
public class DiscoveryPromptBuilder {

    public static final String FAMILY = "discovery";
    static final int IDEA_COUNT = 4;
    static final int VARIANT_COUNT = 3;
    static final int ANGLE_COUNT = 5;

    /** Server-shuffled angles push the model towards genuinely different ideas. */
    static final List<String> ANGLES = List.of(
            "a tool the developer would personally use every week",
            "a product for a small business, school or nonprofit",
            "a developer tool or CLI that improves an engineering workflow",
            "a data-heavy system with interesting processing or analytics",
            "an integration hub that connects external APIs into something new",
            "an AI-assisted workflow with a clear human in the loop",
            "a real-time or event-driven system",
            "an open-source library or self-hostable service others could adopt",
            "a learning or teaching tool",
            "a reliability, security or observability project");

    private static final String NO_PROFILE =
            "No profile provided. Assume an intermediate developer and state that assumption.";

    private final PromptRegistry registry;
    private final int version;

    public DiscoveryPromptBuilder(PromptRegistry registry,
            @Value("${devforge.ai.prompt-versions.discovery:1}") int version) {
        this.registry = registry;
        this.version = version;
        for (String part : List.of("system", "search", "generate", "surprise", "refine", "variant")) {
            if (!registry.has(FAMILY, version, part)) {
                throw new IllegalStateException("Missing prompt template " + FAMILY + "/v" + version + "." + part);
            }
        }
    }

    public int version() {
        return version;
    }

    /**
     * What the prompt needs about the request; {@code previousIdeas} is only used for refinements
     * and {@code parentIdea} only for VARIANT requests.
     */
    public record PromptInput(
            DiscoveryMode kind,
            @Nullable String query,
            @Nullable SearchFilters filters,
            @Nullable WizardConfig config,
            @Nullable String refinement,
            List<IdeaSummaryView> previousIdeas,
            @Nullable IdeaDetailView parentIdea,
            @Nullable String profileSummary) {
    }

    public record Prompt(String part, List<ChatMessage> messages, Expectations expectations) {
    }

    public Prompt build(PromptInput input) {
        String profile = input.profileSummary() == null || input.profileSummary().isBlank()
                ? NO_PROFILE : input.profileSummary();
        String angles = pickAngles();
        String count = String.valueOf(input.kind() == DiscoveryMode.VARIANT ? VARIANT_COUNT : IDEA_COUNT);
        String part;
        Map<String, String> variables;

        if (input.refinement() != null) {
            part = "refine";
            variables = Map.of(
                    "original", originalRequest(input),
                    "filters", switch (input.kind()) {
                        case GENERATE -> renderConfig(input.config());
                        case VARIANT -> renderIdea(input.parentIdea());
                        default -> renderFilters(input.filters());
                    },
                    "previousIdeas", renderPreviousIdeas(input.previousIdeas()),
                    "instruction", input.refinement(),
                    "profile", profile, "angles", angles, "count", count);
        } else {
            switch (input.kind()) {
                case SEARCH -> {
                    part = "search";
                    variables = Map.of("query", nullToEmpty(input.query()), "filters", renderFilters(input.filters()),
                            "profile", profile, "angles", angles, "count", count);
                }
                case GENERATE -> {
                    part = "generate";
                    String freeText = input.config() == null || input.config().freeText() == null
                            || input.config().freeText().isBlank() ? "(none)" : input.config().freeText();
                    variables = Map.of("config", renderConfig(input.config()), "freeText", freeText,
                            "profile", profile, "angles", angles, "count", count);
                }
                case VARIANT -> {
                    part = "variant";
                    String instruction = input.query() == null || input.query().isBlank() ? "(none)" : input.query();
                    variables = Map.of("idea", renderIdea(input.parentIdea()), "instruction", instruction,
                            "profile", profile, "angles", angles, "count", count);
                }
                default -> {
                    part = "surprise";
                    variables = Map.of("profile", profile, "angles", angles, "count", count);
                }
            }
        }
        List<ChatMessage> messages = List.of(
                ChatMessage.system(registry.render(FAMILY, version, "system", Map.of())),
                ChatMessage.user(registry.render(FAMILY, version, part, variables)));
        return new Prompt(part, messages, expectations(input));
    }

    static Expectations expectations(PromptInput input) {
        if (input.kind() == DiscoveryMode.GENERATE && input.config() != null) {
            WizardConfig c = input.config();
            return new Expectations(c.difficulty(), c.duration(),
                    c.mustInclude().contains(MustInclude.AI_CAPABILITIES),
                    c.mustInclude().contains(MustInclude.EXTERNAL_APIS));
        }
        if (input.kind() == DiscoveryMode.SEARCH && input.filters() != null) {
            SearchFilters f = input.filters();
            return new Expectations(f.difficulty(), f.duration(), f.aiRequired(), f.externalApisRequired());
        }
        return Expectations.none();
    }

    static String renderFilters(@Nullable SearchFilters filters) {
        if (filters == null) {
            return "- None";
        }
        List<String> lines = new ArrayList<>();
        add(lines, "Difficulty", filters.difficulty());
        if (!filters.technologies().isEmpty()) {
            lines.add("- Technologies: " + String.join(", ", filters.technologies()));
        }
        if (filters.category() != null && !filters.category().isBlank()) {
            lines.add("- Category: " + filters.category());
        }
        add(lines, "Duration", filters.duration());
        add(lines, "Project type", filters.projectType());
        add(lines, "Team", filters.teamSize());
        if (filters.aiRequired()) {
            lines.add("- Must include AI capabilities");
        }
        if (filters.externalApisRequired()) {
            lines.add("- Must integrate external APIs");
        }
        if (filters.portfolioOriented()) {
            lines.add("- Should be portfolio-oriented");
        }
        if (filters.realWorldProduct()) {
            lines.add("- Should be a real-world product people would use");
        }
        return lines.isEmpty() ? "- None" : String.join("\n", lines);
    }

    static String renderConfig(@Nullable WizardConfig config) {
        if (config == null) {
            return "- Everything: AI decides";
        }
        List<String> lines = new ArrayList<>();
        lines.add("- Difficulty: " + labelOrAi(config.difficulty()));
        lines.add("- Duration: " + labelOrAi(config.duration()));
        lines.add("- Project type: " + labelOrAi(config.projectType()));
        lines.add("- Technology preference: " + labelOrAi(config.technologyPreference()));
        lines.add("- Complexity: " + labelOrAi(config.complexity()));
        lines.add("- Team: " + labelOrAi(config.teamSize()));
        lines.add("- Purpose: " + labelOrAi(config.orientation()));
        if (!config.mustInclude().isEmpty()) {
            lines.add("- Must include: " + config.mustInclude().stream()
                    .sorted()
                    .map(MustInclude::label)
                    .collect(Collectors.joining(", ")));
        }
        return String.join("\n", lines);
    }

    private static String originalRequest(PromptInput input) {
        return switch (input.kind()) {
            case SEARCH -> nullToEmpty(input.query());
            case GENERATE -> "Guided generator run with the preferences below.";
            case SURPRISE -> "Surprise me (no request; based on the profile).";
            case VARIANT -> "Alternative versions of an existing idea (below)"
                    + (input.query() == null ? "." : ", with this direction: " + input.query());
        };
    }

    /** The idea being varied: enough for the model to keep its core and change its shape. */
    static String renderIdea(@Nullable IdeaDetailView idea) {
        if (idea == null) {
            return "- (unknown)";
        }
        IdeaSummaryView s = idea.summary();
        List<String> lines = new ArrayList<>();
        lines.add("- Title: " + s.title());
        lines.add("- Summary: " + s.summary());
        lines.add("- Category: " + s.category());
        lines.add("- Difficulty: " + s.difficulty().label());
        lines.add("- Duration: " + s.duration().label());
        lines.add("- Problem: " + idea.details().problemStatement());
        lines.add("- Stack: " + idea.technologies().stream()
                .map(t -> t.technology().name() + " (" + t.role().name().toLowerCase(Locale.ROOT) + ")")
                .collect(Collectors.joining(", ")));
        lines.add("- MVP features: " + idea.features().stream()
                .filter(IdeaFeature::mvp)
                .map(IdeaFeature::title)
                .collect(Collectors.joining(", ")));
        return String.join("\n", lines);
    }

    private static String renderPreviousIdeas(List<IdeaSummaryView> ideas) {
        if (ideas.isEmpty()) {
            return "- (none)";
        }
        return ideas.stream()
                .map(i -> "- " + i.title() + ": " + i.summary())
                .collect(Collectors.joining("\n"));
    }

    private static String pickAngles() {
        List<String> shuffled = new ArrayList<>(ANGLES);
        Collections.shuffle(shuffled, ThreadLocalRandom.current());
        return shuffled.stream().limit(ANGLE_COUNT).map(a -> "- " + a).collect(Collectors.joining("\n"));
    }

    private static void add(List<String> lines, String name, @Nullable Labeled value) {
        if (value != null) {
            lines.add("- " + name + ": " + value.label());
        }
    }

    private static String labelOrAi(@Nullable Labeled value) {
        return value == null ? "AI decides" : value.label();
    }

    private static String nullToEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }
}
