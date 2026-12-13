package com.devforge.roadmap.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.roadmap.domain.RoadmapPhaseType;
import com.devforge.roadmap.domain.RoadmapStatus;
import com.devforge.roadmap.domain.TaskPriority;
import com.devforge.roadmap.domain.TaskScope;
import com.devforge.roadmap.domain.TaskStatus;

/** Commands and read models of the roadmap module. */
public final class RoadmapViews {

    private RoadmapViews() {
    }

    /**
     * Progress over non-skipped tasks. {@code percent} is weighted by effort so a finished
     * 20-hour task counts more than a finished 1-hour one.
     */
    public record Progress(int doneTasks, int totalTasks, int mvpDone, int mvpTotal, int effortDone,
            int effortTotal, int percent) {

        public static Progress of(int doneTasks, int totalTasks, int mvpDone, int mvpTotal, int effortDone,
                int effortTotal) {
            int percent = effortTotal > 0 ? Math.round(100f * effortDone / effortTotal)
                    : totalTasks > 0 ? Math.round(100f * doneTasks / totalTasks) : 0;
            return new Progress(doneTasks, totalTasks, mvpDone, mvpTotal, effortDone, effortTotal, percent);
        }

        static Progress of(List<TaskView> tasks) {
            List<TaskView> counted = tasks.stream().filter(t -> t.status() != TaskStatus.SKIPPED).toList();
            List<TaskView> mvp = counted.stream().filter(t -> t.scope() == TaskScope.MVP).toList();
            return of(
                    (int) counted.stream().filter(TaskView::done).count(),
                    counted.size(),
                    (int) mvp.stream().filter(TaskView::done).count(),
                    mvp.size(),
                    counted.stream().filter(TaskView::done).mapToInt(TaskView::effortHours).sum(),
                    counted.stream().mapToInt(TaskView::effortHours).sum());
        }
    }

    public record TaskView(
            UUID id,
            UUID phaseId,
            String title,
            String description,
            int effortHours,
            TaskPriority priority,
            TaskStatus status,
            TaskScope scope,
            List<String> acceptanceCriteria,
            List<UUID> dependsOn,
            int position,
            boolean custom,
            @Nullable Instant completedAt,
            long version) {

        boolean done() {
            return status == TaskStatus.DONE;
        }
    }

    public record PhaseView(UUID id, RoadmapPhaseType phase, String summary, List<TaskView> tasks,
            Progress progress) {
    }

    public record RoadmapView(
            UUID id,
            UUID ideaId,
            int versionNo,
            boolean current,
            RoadmapStatus status,
            ProjectDuration timeframe,
            int hoursPerWeek,
            int budgetHours,
            @Nullable String refinement,
            @Nullable String summary,
            List<String> assumptions,
            List<PhaseView> phases,
            Progress progress,
            @Nullable String errorCode,
            @Nullable String errorMessage,
            Instant createdAt,
            @Nullable Instant completedAt,
            @Nullable RoadmapSchedule schedule) {
    }

    /** A version in the roadmap history of an idea. */
    public record RoadmapVersionView(
            UUID id,
            int versionNo,
            boolean current,
            RoadmapStatus status,
            ProjectDuration timeframe,
            int hoursPerWeek,
            @Nullable String refinement,
            Instant createdAt,
            @Nullable Instant completedAt) {
    }

    public record GenerateCommand(
            @Nullable ProjectDuration timeframe,
            @Nullable Integer hoursPerWeek,
            @Nullable String refinement) {
    }

    /** {@code null} fields are left unchanged; {@code dependsOn} replaces all dependencies. */
    public record TaskUpdate(
            @Nullable String title,
            @Nullable String description,
            @Nullable Integer effortHours,
            @Nullable TaskPriority priority,
            @Nullable TaskStatus status,
            @Nullable TaskScope scope,
            @Nullable List<String> acceptanceCriteria,
            @Nullable List<UUID> dependsOn,
            long version) {
    }

    public record NewTask(
            UUID phaseId,
            String title,
            @Nullable String description,
            @Nullable Integer effortHours,
            @Nullable TaskPriority priority,
            @Nullable TaskScope scope,
            @Nullable List<String> acceptanceCriteria) {
    }
}
