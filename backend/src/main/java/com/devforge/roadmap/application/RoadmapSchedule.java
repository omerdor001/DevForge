package com.devforge.roadmap.application;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.devforge.roadmap.application.RoadmapViews.PhaseView;
import com.devforge.roadmap.application.RoadmapViews.TaskView;
import com.devforge.roadmap.domain.TaskStatus;

/**
 * Calendar estimate for the remaining work: one developer works through the open tasks in roadmap
 * order (phase, then position) at the roadmap's weekly hours, starting today. Done and skipped
 * tasks take no time. Each estimate is the day by which the cumulative remaining effort up to and
 * including that task is spent, rounded up to a whole day.
 *
 * @param startsOn       the day the estimate starts from (today, UTC)
 * @param finish         estimated finish of the whole roadmap; {@code null} when nothing is left
 * @param remainingHours effort of the open tasks
 */
public record RoadmapSchedule(LocalDate startsOn, @Nullable LocalDate finish, int remainingHours,
        List<PhaseEstimate> phases, List<TaskEstimate> tasks) {

    /** {@code finish} is {@code null} when the phase has no open task. */
    public record PhaseEstimate(UUID phaseId, @Nullable LocalDate finish) {
    }

    public record TaskEstimate(UUID taskId, LocalDate finish) {
    }

    public static RoadmapSchedule of(List<PhaseView> phases, int hoursPerWeek, LocalDate today) {
        if (hoursPerWeek <= 0) {
            throw new IllegalArgumentException("hoursPerWeek must be positive");
        }
        int cumulative = 0;
        LocalDate finish = null;
        List<PhaseEstimate> phaseEstimates = new ArrayList<>();
        List<TaskEstimate> taskEstimates = new ArrayList<>();
        for (PhaseView phase : phases) {
            LocalDate phaseFinish = null;
            for (TaskView task : phase.tasks()) {
                if (!isOpen(task)) {
                    continue;
                }
                cumulative += task.effortHours();
                phaseFinish = today.plusDays(daysFor(cumulative, hoursPerWeek));
                taskEstimates.add(new TaskEstimate(task.id(), phaseFinish));
            }
            phaseEstimates.add(new PhaseEstimate(phase.id(), phaseFinish));
            if (phaseFinish != null) {
                finish = phaseFinish;
            }
        }
        return new RoadmapSchedule(today, finish, cumulative, List.copyOf(phaseEstimates),
                List.copyOf(taskEstimates));
    }

    static boolean isOpen(TaskView task) {
        return task.status() == TaskStatus.TODO || task.status() == TaskStatus.IN_PROGRESS;
    }

    /** Whole days needed for {@code hours} at {@code hoursPerWeek}, rounded up. */
    static long daysFor(int hours, int hoursPerWeek) {
        return ((long) hours * 7 + hoursPerWeek - 1) / hoursPerWeek;
    }

    public @Nullable LocalDate finishOf(UUID taskId) {
        return tasks.stream().filter(t -> t.taskId().equals(taskId)).map(TaskEstimate::finish).findFirst()
                .orElse(null);
    }

    public @Nullable LocalDate finishOfPhase(UUID phaseId) {
        return phases.stream().filter(p -> p.phaseId().equals(phaseId)).map(PhaseEstimate::finish)
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }
}
