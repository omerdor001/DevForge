package com.devforge.mentor.application;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;

import com.devforge.idea.application.IdeaViews.IdeaDetailView;
import com.devforge.idea.domain.IdeaFeature;
import com.devforge.mentor.domain.MentorMessage.Role;
import com.devforge.roadmap.application.RoadmapViews.PhaseView;
import com.devforge.roadmap.application.RoadmapViews.RoadmapView;
import com.devforge.roadmap.application.RoadmapViews.TaskView;
import com.devforge.roadmap.domain.TaskStatus;

/**
 * Pure functions that decide what the mentor model sees: a compact project description (idea,
 * stack, roadmap progress, the task in focus) and a window of recent messages within a budget.
 * Older messages outside the window are folded into the conversation's rolling summary.
 */
public final class MentorContextBuilder {

    /** Rough character budget for recent history (about 6k tokens at ~4 characters per token). */
    public static final int MAX_HISTORY_CHARS = 24_000;
    public static final int MAX_HISTORY_MESSAGES = 16;
    static final int MAX_PROJECT_CHARS = 8_000;
    static final int MAX_ROADMAP_TASKS = 40;
    private static final int MAX_ARCHITECTURE = 1_200;

    private MentorContextBuilder() {
    }

    public record HistoryMessage(int seq, Role role, String content) {
    }

    /**
     * @param window messages sent verbatim, oldest first; never starts with an assistant message
     * @param toFold older messages, oldest first, that must be folded into the summary first
     */
    public record Plan(List<HistoryMessage> window, List<HistoryMessage> toFold) {
    }

    /**
     * Splits the unsummarised history (oldest first) into a recent window and the rest. The window
     * holds at most {@link #MAX_HISTORY_MESSAGES} messages and {@code maxChars} characters, but
     * always at least the newest message.
     */
    public static Plan plan(List<HistoryMessage> history, int maxMessages, int maxChars) {
        int start = history.size();
        int chars = 0;
        while (start > 0) {
            HistoryMessage candidate = history.get(start - 1);
            boolean first = start == history.size();
            if (!first && (history.size() - start >= maxMessages || chars + candidate.content().length() > maxChars)) {
                break;
            }
            chars += candidate.content().length();
            start--;
        }
        // Start the window on a user turn so the model never sees an answer without its question.
        while (start < history.size() && history.get(start).role() == Role.ASSISTANT) {
            start++;
        }
        return new Plan(List.copyOf(history.subList(start, history.size())),
                List.copyOf(history.subList(0, start)));
    }

    /** The project as the mentor should know it. */
    public static String project(IdeaDetailView idea, @Nullable RoadmapView roadmap, @Nullable TaskView focus) {
        var s = idea.summary();
        List<String> lines = new ArrayList<>();
        lines.add("Project: " + s.title());
        lines.add("Summary: " + s.summary());
        lines.add("Difficulty: " + s.difficulty().label() + "; planned duration: " + s.duration().label());
        lines.add("Problem: " + idea.details().problemStatement());
        lines.add("MVP features: " + idea.features().stream()
                .filter(IdeaFeature::mvp)
                .map(IdeaFeature::title)
                .collect(Collectors.joining(", ")));
        lines.add("Chosen stack: " + idea.technologies().stream()
                .map(t -> t.technology().name() + " (" + t.role().name().toLowerCase(Locale.ROOT) + ")")
                .collect(Collectors.joining(", ")));
        String architecture = idea.details().architectureOverview();
        lines.add("Architecture: " + (architecture.length() > MAX_ARCHITECTURE
                ? architecture.substring(0, MAX_ARCHITECTURE) + "…" : architecture));
        lines.add("");
        lines.add(roadmap == null ? "Roadmap: none yet. The developer has not planned the work in DevForge."
                : roadmap(roadmap));
        if (focus != null) {
            lines.add("");
            lines.add("The developer is asking about this task:");
            lines.add("- Title: " + focus.title());
            lines.add("- Status: " + focus.status().label() + "; scope: " + focus.scope().label()
                    + "; effort: " + focus.effortHours() + " h");
            if (!focus.description().isBlank()) {
                lines.add("- Description: " + focus.description());
            }
            if (!focus.acceptanceCriteria().isEmpty()) {
                lines.add("- Acceptance criteria: " + String.join("; ", focus.acceptanceCriteria()));
            }
        }
        String text = String.join("\n", lines);
        return text.length() > MAX_PROJECT_CHARS ? text.substring(0, MAX_PROJECT_CHARS) + "…" : text;
    }

    /** Progress plus the tasks most relevant now: unfinished work first, current phase first. */
    static String roadmap(RoadmapView roadmap) {
        List<String> lines = new ArrayList<>();
        var p = roadmap.progress();
        PhaseView current = currentPhase(roadmap);
        lines.add("Roadmap progress: " + p.percent() + "% (" + p.doneTasks() + " of " + p.totalTasks()
                + " tasks done; MVP " + p.mvpDone() + " of " + p.mvpTotal() + ").");
        lines.add("Current phase: " + (current == null ? "all phases finished" : current.phase().label()) + ".");
        lines.add("Tasks (status, scope):");
        List<String> taskLines = new ArrayList<>();
        int listed = 0;
        List<PhaseView> phases = new ArrayList<>(roadmap.phases());
        if (current != null) {
            Collections.rotate(phases, -phases.indexOf(current));
        }
        for (PhaseView phase : phases) {
            for (TaskView task : phase.tasks()) {
                if (listed++ >= MAX_ROADMAP_TASKS) {
                    break;
                }
                taskLines.add("- [" + task.status().label() + "] " + phase.phase().label() + ": " + task.title()
                        + " (" + task.scope().label() + ")");
            }
        }
        lines.addAll(taskLines);
        int total = roadmap.phases().stream().mapToInt(ph -> ph.tasks().size()).sum();
        if (total > MAX_ROADMAP_TASKS) {
            lines.add("- … and " + (total - MAX_ROADMAP_TASKS) + " more tasks");
        }
        return String.join("\n", lines);
    }

    /** The first phase that still has unfinished (not done, not skipped) tasks. */
    static @Nullable PhaseView currentPhase(RoadmapView roadmap) {
        return roadmap.phases().stream()
                .filter(ph -> ph.tasks().stream()
                        .anyMatch(t -> t.status() != TaskStatus.DONE && t.status() != TaskStatus.SKIPPED))
                .findFirst()
                .orElse(null);
    }
}
