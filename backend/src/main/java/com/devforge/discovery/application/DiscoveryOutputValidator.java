package com.devforge.discovery.application;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;

import com.devforge.ai.StructuredCall.OutputValidator;
import com.devforge.common.domain.ProjectDuration;
import com.devforge.discovery.application.DiscoveryOutput.IdeaOutput;
import com.devforge.idea.domain.Difficulty;
import com.devforge.idea.domain.TechRole;
import com.devforge.profile.domain.Slugs;

/**
 * Domain rules for generated ideas that the schema cannot express. Each problem is phrased so it
 * can be sent back to the model in a repair attempt.
 */
public final class DiscoveryOutputValidator implements OutputValidator<DiscoveryOutput> {

    /** Title-token overlap above which two ideas count as the same concept. */
    static final double MAX_TITLE_SIMILARITY = 0.6;
    /** Stack overlap above which two ideas in the same category count as near-duplicates. */
    static final double MAX_STACK_SIMILARITY = 0.8;

    private static final Pattern GENERIC = Pattern.compile(
            "\\b(to-?do|todo list|chat app|crud app|calculator|weather app)\\b", Pattern.CASE_INSENSITIVE);
    private static final Set<String> STOP_WORDS = Set.of("a", "an", "the", "for", "and", "of", "with", "to", "app",
            "tool", "platform", "system", "service");

    /** Hard requirements taken from filters or the wizard; {@code null} means unconstrained. */
    public record Expectations(
            @Nullable Difficulty difficulty,
            @Nullable ProjectDuration duration,
            boolean requiresAi,
            boolean requiresExternalApis) {

        public static Expectations none() {
            return new Expectations(null, null, false, false);
        }
    }

    private final Expectations expectations;

    public DiscoveryOutputValidator(Expectations expectations) {
        this.expectations = expectations;
    }

    @Override
    public List<String> problems(DiscoveryOutput output) {
        List<String> problems = new ArrayList<>();
        List<IdeaOutput> ideas = output.ideas();

        Set<Integer> ranks = ideas.stream().map(IdeaOutput::relevanceRank).collect(Collectors.toSet());
        if (ranks.size() != ideas.size()) {
            problems.add("relevanceRank values must be unique (1 to " + ideas.size() + ").");
        }

        for (int i = 0; i < ideas.size(); i++) {
            IdeaOutput idea = ideas.get(i);
            String label = "Idea " + (i + 1) + " ('" + idea.title() + "')";
            if (GENERIC.matcher(idea.title()).find()) {
                problems.add(label + " is a generic tutorial-style project. Replace it with a specific, "
                        + "practical idea.");
            }
            if (idea.features().stream().noneMatch(DiscoveryOutput.FeatureOutput::mvp)) {
                problems.add(label + " must mark at least one feature as mvp.");
            }
            if (expectations.difficulty() != null && idea.difficulty() != expectations.difficulty()) {
                problems.add(label + " must have difficulty " + expectations.difficulty()
                        + " as the developer requested.");
            }
            if (expectations.duration() != null && idea.estimatedDuration() != expectations.duration()) {
                problems.add(label + " must fit the requested duration " + expectations.duration() + ".");
            }
            if (expectations.requiresAi() && idea.stack().stream().noneMatch(s -> s.role() == TechRole.AI)) {
                problems.add(label + " must include AI capabilities (a stack entry with role AI).");
            }
            if (expectations.requiresExternalApis() && idea.integrations().isEmpty()) {
                problems.add(label + " must include at least one external API integration.");
            }
            for (int j = i + 1; j < ideas.size(); j++) {
                IdeaOutput other = ideas.get(j);
                if (tooSimilar(idea, other)) {
                    problems.add(label + " and idea " + (j + 1) + " ('" + other.title() + "') are variations of "
                            + "the same concept. Make them meaningfully different.");
                }
            }
        }
        return problems;
    }

    static boolean tooSimilar(IdeaOutput a, IdeaOutput b) {
        Set<String> titleA = titleTokens(a.title());
        Set<String> titleB = titleTokens(b.title());
        if (titleA.equals(titleB) || jaccard(titleA, titleB) > MAX_TITLE_SIMILARITY) {
            return true;
        }
        boolean sameCategory = a.category().trim().equalsIgnoreCase(b.category().trim());
        return sameCategory && jaccard(stack(a), stack(b)) >= MAX_STACK_SIMILARITY;
    }

    private static Set<String> titleTokens(String title) {
        return Arrays.stream(title.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(t -> !t.isEmpty() && !STOP_WORDS.contains(t))
                .collect(Collectors.toSet());
    }

    private static Set<String> stack(IdeaOutput idea) {
        return idea.stack().stream().map(s -> Slugs.of(s.name())).collect(Collectors.toSet());
    }

    static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) {
            return 1.0;
        }
        Set<String> intersection = new HashSet<>(a);
        intersection.retainAll(b);
        Set<String> union = new HashSet<>(a);
        union.addAll(b);
        return (double) intersection.size() / union.size();
    }
}
