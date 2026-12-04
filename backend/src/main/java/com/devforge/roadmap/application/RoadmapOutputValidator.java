package com.devforge.roadmap.application;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.devforge.ai.StructuredCall.OutputValidator;
import com.devforge.roadmap.application.RoadmapOutput.PhaseOutput;
import com.devforge.roadmap.application.RoadmapOutput.TaskOutput;
import com.devforge.roadmap.domain.RoadmapBudget;
import com.devforge.roadmap.domain.RoadmapPhaseType;
import com.devforge.roadmap.domain.TaskGraph;
import com.devforge.roadmap.domain.TaskScope;

/**
 * Domain rules for a generated roadmap. Problems are phrased so they can be sent back to the
 * model for one repair attempt.
 */
public final class RoadmapOutputValidator implements OutputValidator<RoadmapOutput> {

    static final int MAX_TASKS = 60;

    private final int budgetHours;

    public RoadmapOutputValidator(int budgetHours) {
        this.budgetHours = budgetHours;
    }

    /** Keys are compared case-insensitively and trimmed. */
    static String normalizeKey(String key) {
        return key.strip().toUpperCase(Locale.ROOT);
    }

    @Override
    public List<String> problems(RoadmapOutput output) {
        List<String> problems = new ArrayList<>();

        Set<RoadmapPhaseType> seen = EnumSet.noneOf(RoadmapPhaseType.class);
        for (PhaseOutput phase : output.phases()) {
            if (!seen.add(phase.phase())) {
                problems.add("Phase " + phase.phase() + " appears more than once; include each phase exactly once.");
            }
        }
        for (RoadmapPhaseType phase : RoadmapPhaseType.values()) {
            if (!seen.contains(phase)) {
                problems.add("Phase " + phase + " is missing; include all five phases.");
            }
        }

        List<TaskOutput> tasks = output.phases().stream().flatMap(p -> p.tasks().stream()).toList();
        if (tasks.size() > MAX_TASKS) {
            problems.add("The roadmap has " + tasks.size() + " tasks; keep it to at most " + MAX_TASKS + ".");
        }

        Map<String, TaskOutput> byKey = new LinkedHashMap<>();
        for (TaskOutput task : tasks) {
            if (byKey.putIfAbsent(normalizeKey(task.key()), task) != null) {
                problems.add("Task key '" + task.key() + "' is used more than once; keys must be unique.");
            }
        }

        Map<String, Set<String>> edges = new HashMap<>();
        for (TaskOutput task : tasks) {
            String key = normalizeKey(task.key());
            Set<String> deps = edges.computeIfAbsent(key, k -> new HashSet<>());
            for (String dependency : task.dependsOn()) {
                String target = normalizeKey(dependency);
                if (target.equals(key)) {
                    problems.add("Task '" + task.key() + "' depends on itself.");
                } else if (!byKey.containsKey(target)) {
                    problems.add("Task '" + task.key() + "' depends on unknown key '" + dependency
                            + "'; dependsOn may only contain keys of tasks in this roadmap.");
                } else {
                    deps.add(target);
                }
            }
        }
        TaskGraph.findCycle(edges).ifPresent(cycle -> problems.add(
                "Dependencies form a cycle (" + String.join(" -> ", cycle) + "); remove one of these dependencies."));

        boolean developmentMvp = output.phases().stream()
                .filter(p -> p.phase() == RoadmapPhaseType.DEVELOPMENT)
                .flatMap(p -> p.tasks().stream())
                .anyMatch(t -> t.scope() == TaskScope.MVP);
        if (seen.contains(RoadmapPhaseType.DEVELOPMENT) && !developmentMvp) {
            problems.add("The DEVELOPMENT phase needs at least one MVP task.");
        }

        int mvpHours = tasks.stream()
                .filter(t -> t.scope() == TaskScope.MVP)
                .mapToInt(TaskOutput::effortHours)
                .sum();
        int maxMvp = RoadmapBudget.maxMvpHours(budgetHours);
        if (mvpHours > maxMvp) {
            problems.add("MVP tasks add up to " + mvpHours + " hours, but the time budget is " + budgetHours
                    + " hours (at most " + maxMvp + " for the MVP). Reduce MVP scope or mark tasks OPTIONAL.");
        }
        return problems;
    }
}
