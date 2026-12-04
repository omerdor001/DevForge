package com.devforge.explore.application;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.devforge.ai.prompt.PromptRegistry;
import com.devforge.ai.provider.ChatMessage;
import com.devforge.explore.domain.CompareCriterion;
import com.devforge.explore.domain.StackCriterion;
import com.devforge.idea.application.IdeaViews.IdeaDetailView;
import com.devforge.idea.domain.IdeaFeature;

/** Renders exploration prompts (family {@code explore}). */
@Component
public class ExplorePromptBuilder {

    public static final String FAMILY = "explore";
    private static final int MAX_ARCHITECTURE = 1200;
    private static final String NO_PROFILE =
            "No profile provided. Assume an intermediate developer and state that assumption where it matters.";

    private final PromptRegistry registry;
    private final int version;

    public ExplorePromptBuilder(PromptRegistry registry,
            @Value("${devforge.ai.prompt-versions.explore:1}") int version) {
        this.registry = registry;
        this.version = version;
        for (String part : List.of("system", "compare", "architecture", "stack")) {
            if (!registry.has(FAMILY, version, part)) {
                throw new IllegalStateException("Missing prompt template " + FAMILY + "/v" + version + "." + part);
            }
        }
    }

    public int version() {
        return version;
    }

    public List<ChatMessage> compare(List<IdeaDetailView> ideas, List<String> keys, @Nullable String profile) {
        List<String> blocks = new ArrayList<>();
        for (int i = 0; i < ideas.size(); i++) {
            blocks.add("Idea " + keys.get(i) + ":\n" + renderIdea(ideas.get(i)));
        }
        return messages("compare", Map.of(
                "ideas", String.join("\n\n", blocks),
                "rubric", rubric(Arrays.asList(CompareCriterion.values())),
                "profile", profile(profile)));
    }

    public List<ChatMessage> architecture(IdeaDetailView idea, @Nullable String profile) {
        return messages("architecture", Map.of("idea", renderIdea(idea), "profile", profile(profile)));
    }

    public List<ChatMessage> stacks(IdeaDetailView idea, List<List<String>> requested, @Nullable String profile) {
        String stacks;
        if (requested.isEmpty()) {
            stacks = "None given. Choose three realistic stacks for this project: the project's recommended stack "
                    + "as S1, then two credible alternatives (S2, S3), at least one of which serves the "
                    + "developer's learning goals.";
        } else {
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < requested.size(); i++) {
                lines.add("- S" + (i + 1) + ": " + String.join(", ", requested.get(i)));
            }
            stacks = "Use exactly these stacks, in this order, with these keys. Add supporting technologies "
                    + "where the project needs them.\n<user_request>\n" + String.join("\n", lines)
                    + "\n</user_request>";
        }
        return messages("stack", Map.of(
                "idea", renderIdea(idea),
                "stacks", stacks,
                "rubric", rubric(Arrays.asList(StackCriterion.values())),
                "profile", profile(profile)));
    }

    private List<ChatMessage> messages(String part, Map<String, String> variables) {
        return List.of(
                ChatMessage.system(registry.render(FAMILY, version, "system", Map.of())),
                ChatMessage.user(registry.render(FAMILY, version, part, variables)));
    }

    private static String profile(@Nullable String profile) {
        return profile == null || profile.isBlank() ? NO_PROFILE : profile;
    }

    static String rubric(List<? extends Enum<?>> criteria) {
        return criteria.stream().map(c -> {
            if (c instanceof CompareCriterion cc) {
                return line(cc.name(), cc.question(), cc.scoreOne(), cc.scoreFive());
            }
            StackCriterion sc = (StackCriterion) c;
            return line(sc.name(), sc.question(), sc.scoreOne(), sc.scoreFive());
        }).collect(Collectors.joining("\n"));
    }

    private static String line(String name, String question, String one, String five) {
        return "- " + name + ": " + question + " 1 = " + one + ". 5 = " + five + ".";
    }

    static String renderIdea(IdeaDetailView idea) {
        var s = idea.summary();
        List<String> lines = new ArrayList<>();
        lines.add("- Title: " + s.title());
        lines.add("- Summary: " + s.summary());
        lines.add("- Difficulty: " + s.difficulty().label());
        lines.add("- Duration: " + s.duration().label() + " (about " + s.estimatedHours() + " hours)");
        lines.add("- Problem: " + idea.details().problemStatement());
        lines.add("- MVP features: " + idea.features().stream()
                .filter(IdeaFeature::mvp)
                .map(IdeaFeature::title)
                .collect(Collectors.joining(", ")));
        lines.add("- Stack: " + idea.technologies().stream()
                .map(t -> t.technology().name() + " (" + t.role().name().toLowerCase(Locale.ROOT) + ")")
                .collect(Collectors.joining(", ")));
        String architecture = idea.details().architectureOverview();
        if (architecture.length() > MAX_ARCHITECTURE) {
            architecture = architecture.substring(0, MAX_ARCHITECTURE) + "…";
        }
        lines.add("- Architecture: " + architecture);
        lines.add("- Challenges: " + String.join("; ", idea.details().challenges()));
        lines.add("- Learning outcomes: " + String.join("; ", idea.details().learningOutcomes()));
        return String.join("\n", lines);
    }
}
