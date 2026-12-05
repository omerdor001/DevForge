package com.devforge.roadmap.application;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import com.devforge.roadmap.application.RoadmapViews.PhaseView;
import com.devforge.roadmap.application.RoadmapViews.Progress;
import com.devforge.roadmap.application.RoadmapViews.RoadmapView;
import com.devforge.roadmap.application.RoadmapViews.TaskView;
import com.devforge.roadmap.domain.TaskStatus;

/**
 * Renders a roadmap as a GitHub-flavoured Markdown checklist. Text from the model or the user is
 * escaped, so a task title cannot inject headings, links or HTML into the document.
 */
public final class RoadmapMarkdown {

    private static final Pattern SPECIAL = Pattern.compile("([\\\\`*_\\[\\]<>#|~])");

    private RoadmapMarkdown() {
    }

    public static String render(String ideaTitle, RoadmapView roadmap) {
        Map<UUID, String> titles = new HashMap<>();
        roadmap.phases().forEach(p -> p.tasks().forEach(t -> titles.put(t.id(), t.title())));
        RoadmapSchedule schedule = roadmap.schedule();

        StringBuilder md = new StringBuilder();
        md.append("# ").append(inline(ideaTitle)).append(": roadmap\n\n");
        Progress progress = roadmap.progress();
        md.append("Version ").append(roadmap.versionNo()).append(" · ").append(roadmap.timeframe().label())
                .append(" at ").append(roadmap.hoursPerWeek()).append(" h/week · ").append(progress.percent())
                .append("% done (").append(progress.doneTasks()).append(" of ").append(progress.totalTasks())
                .append(" tasks)\n");
        if (schedule != null) {
            md.append('\n');
            if (schedule.finish() == null) {
                md.append("All tasks are done or skipped.\n");
            } else {
                md.append("Estimated finish: **").append(schedule.finish()).append("** (")
                        .append(schedule.remainingHours()).append(" h left at ").append(roadmap.hoursPerWeek())
                        .append(" h/week, estimated on ").append(schedule.startsOn()).append(")\n");
            }
        }
        if (roadmap.summary() != null && !roadmap.summary().isBlank()) {
            md.append('\n').append(block(roadmap.summary(), "")).append('\n');
        }
        if (!roadmap.assumptions().isEmpty()) {
            md.append("\n**Assumptions**\n\n");
            roadmap.assumptions().forEach(a -> md.append("- ").append(inline(a)).append('\n'));
        }

        int number = 1;
        for (PhaseView phase : roadmap.phases()) {
            md.append("\n## ").append(number++).append(". ").append(phase.phase().label()).append("\n\n");
            if (phase.summary() != null && !phase.summary().isBlank()) {
                md.append(block(phase.summary(), "")).append("\n\n");
            }
            LocalDate phaseFinish = schedule == null ? null : schedule.finishOfPhase(phase.id());
            md.append('_').append(phase.progress().doneTasks()).append(" of ").append(phase.progress().totalTasks())
                    .append(" done");
            if (phaseFinish != null) {
                md.append(" · estimated finish ").append(phaseFinish);
            }
            md.append("_\n\n");
            if (phase.tasks().isEmpty()) {
                md.append("No tasks.\n");
            }
            for (TaskView task : phase.tasks()) {
                task(md, task, titles, schedule == null ? null : schedule.finishOf(task.id()));
            }
        }
        return md.toString();
    }

    private static void task(StringBuilder md, TaskView task, Map<UUID, String> titles,
            @Nullable LocalDate estimate) {
        boolean skipped = task.status() == TaskStatus.SKIPPED;
        md.append("- [").append(task.status() == TaskStatus.DONE ? 'x' : ' ').append("] ");
        String title = "**" + inline(task.title()) + "**";
        md.append(skipped ? "~~" + title + "~~" : title);
        md.append(" · ").append(task.effortHours()).append(" h · ").append(task.priority().label()).append(" · ")
                .append(task.scope().label());
        if (task.status() == TaskStatus.IN_PROGRESS || skipped) {
            md.append(" · ").append(task.status().label().toLowerCase(Locale.ROOT));
        }
        md.append('\n');
        if (task.description() != null && !task.description().isBlank()) {
            md.append(block(task.description(), "  ")).append('\n');
        }
        List<String> dependsOn = task.dependsOn().stream().map(titles::get).filter(t -> t != null)
                .map(RoadmapMarkdown::inline).toList();
        if (!dependsOn.isEmpty()) {
            md.append("  - After: ").append(String.join(", ", dependsOn)).append('\n');
        }
        if (!task.acceptanceCriteria().isEmpty()) {
            md.append("  - Done when:\n");
            task.acceptanceCriteria().forEach(c -> md.append("    - ").append(inline(c)).append('\n'));
        }
        if (task.status() == TaskStatus.DONE && task.completedAt() != null) {
            md.append("  - Completed ").append(task.completedAt().atZone(ZoneOffset.UTC).toLocalDate()).append('\n');
        } else if (estimate != null) {
            md.append("  - Estimated finish ").append(estimate).append('\n');
        }
    }

    /** One line of literal text: Markdown and HTML characters are escaped, line breaks become spaces. */
    static String inline(String text) {
        return SPECIAL.matcher(text.replaceAll("\\s+", " ").strip()).replaceAll("\\\\$1");
    }

    /** Literal paragraphs, each line escaped and indented. */
    static String block(String text, String indent) {
        StringBuilder out = new StringBuilder();
        for (String line : text.strip().split("\\R")) {
            if (!out.isEmpty()) {
                out.append('\n');
            }
            out.append(indent).append(SPECIAL.matcher(line.strip()).replaceAll("\\\\$1"));
        }
        return out.toString();
    }
}
