package com.devforge.explore.application;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import com.devforge.ai.StructuredCall.OutputValidator;
import com.devforge.explore.application.ArchitectureOutput.Component;
import com.devforge.explore.application.ArchitectureOutput.Connection;
import com.devforge.explore.application.ArchitectureOutput.LevelOutput;
import com.devforge.explore.domain.ArchitectureLevel;
import com.devforge.explore.domain.CompareCriterion;
import com.devforge.explore.domain.StackCriterion;
import com.devforge.profile.domain.Slugs;

/**
 * Cross-field rules for exploration outputs. Problems are phrased so they can be sent back to the
 * model for one repair attempt.
 */
public final class ExplorationValidators {

    private ExplorationValidators() {
    }

    static String key(String value) {
        return value.strip().toUpperCase(Locale.ROOT);
    }

    /** {@code keys} are the idea keys given in the prompt (A, B, C). */
    public static OutputValidator<CompareOutput> comparison(List<String> keys) {
        return output -> {
            List<String> problems = new ArrayList<>();
            Set<String> expected = keys.stream().map(ExplorationValidators::key).collect(Collectors.toSet());
            Set<String> seen = new HashSet<>();
            for (CompareOutput.IdeaAssessment idea : output.ideas()) {
                String k = key(idea.key());
                if (!expected.contains(k)) {
                    problems.add("Idea key '" + idea.key() + "' is unknown; use only " + String.join(", ", keys) + ".");
                } else if (!seen.add(k)) {
                    problems.add("Idea " + idea.key() + " is assessed more than once.");
                }
                criteria(idea.ratings().stream().map(CompareOutput.CriterionScore::criterion).toList(),
                        EnumSet.allOf(CompareCriterion.class), "Idea " + idea.key(), problems);
            }
            for (String k : expected) {
                if (!seen.contains(k)) {
                    problems.add("Idea " + k + " is missing; assess every idea.");
                }
            }
            if (!expected.contains(key(output.recommendation().key()))) {
                problems.add("The recommendation must name one of " + String.join(", ", keys) + ".");
            }
            return problems;
        };
    }

    public static OutputValidator<ArchitectureOutput> architecture() {
        return output -> {
            List<String> problems = new ArrayList<>();
            List<ArchitectureLevel> levels = output.levels().stream().map(LevelOutput::level).toList();
            if (!levels.equals(List.of(ArchitectureLevel.values()))) {
                problems.add("Levels must be exactly JUNIOR, MID and SENIOR in that order; got " + levels + ".");
            }
            for (LevelOutput level : output.levels()) {
                String label = "Level " + level.level();
                Set<String> componentKeys = new HashSet<>();
                for (Component component : level.components()) {
                    if (!componentKeys.add(key(component.key()))) {
                        problems.add(label + ": component key '" + component.key() + "' is used more than once.");
                    }
                }
                for (Connection connection : level.connections()) {
                    if (!componentKeys.contains(key(connection.from()))
                            || !componentKeys.contains(key(connection.to()))) {
                        problems.add(label + ": connection " + connection.from() + " -> " + connection.to()
                                + " must connect component keys of the same level.");
                    } else if (key(connection.from()).equals(key(connection.to()))) {
                        problems.add(label + ": connection " + connection.from() + " connects a component to itself.");
                    }
                }
            }
            if (problems.isEmpty()) {
                int junior = output.levels().getFirst().components().size();
                int senior = output.levels().getLast().components().size();
                if (senior <= junior) {
                    problems.add("The SENIOR level must have more components than the JUNIOR level ("
                            + senior + " vs " + junior + "); each level should be progressively more sophisticated.");
                }
            }
            return problems;
        };
    }

    /** {@code requested} are the stacks the user asked for, or empty when the model chooses. */
    public static OutputValidator<StackOutput> stacks(List<List<String>> requested) {
        return output -> {
            List<String> problems = new ArrayList<>();
            if (!requested.isEmpty() && output.stacks().size() != requested.size()) {
                problems.add("Return exactly " + requested.size() + " stacks, one per requested stack, in order.");
            }
            Set<String> keys = new HashSet<>();
            for (int i = 0; i < output.stacks().size(); i++) {
                StackOutput.StackOption stack = output.stacks().get(i);
                if (!keys.add(key(stack.key()))) {
                    problems.add("Stack key '" + stack.key() + "' is used more than once.");
                }
                criteria(stack.ratings().stream().map(StackOutput.StackScore::criterion).toList(),
                        EnumSet.allOf(StackCriterion.class), "Stack " + stack.key(), problems);
                if (i < requested.size()) {
                    Set<String> present = stack.technologies().stream().map(Slugs::of).collect(Collectors.toSet());
                    List<String> missing = requested.get(i).stream()
                            .filter(t -> !present.contains(Slugs.of(t)))
                            .toList();
                    if (!missing.isEmpty()) {
                        problems.add("Stack " + stack.key() + " must include the requested technologies "
                                + String.join(", ", missing) + ".");
                    }
                }
            }
            if (output.bestFitKey() != null && !keys.contains(key(output.bestFitKey()))) {
                problems.add("bestFitKey must be one of the stack keys or null.");
            }
            return problems;
        };
    }

    private static <E extends Enum<E>> void criteria(List<E> given, Set<E> all, String label,
            List<String> problems) {
        Set<E> seen = new HashSet<>();
        for (E criterion : given) {
            if (!seen.add(criterion)) {
                problems.add(label + " rates " + criterion + " more than once.");
            }
        }
        Set<E> missing = EnumSet.copyOf(all);
        missing.removeAll(seen);
        if (!missing.isEmpty()) {
            problems.add(label + " is missing ratings for " + missing + "; rate every criterion exactly once.");
        }
    }
}
