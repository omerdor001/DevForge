package com.devforge.roadmap.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.profile.api.ProfileDtos.OptionResponse;
import com.devforge.roadmap.application.RoadmapService;
import com.devforge.roadmap.application.RoadmapViews.PhaseView;
import com.devforge.roadmap.application.RoadmapViews.Progress;
import com.devforge.roadmap.application.RoadmapViews.RoadmapVersionView;
import com.devforge.roadmap.application.RoadmapViews.RoadmapView;
import com.devforge.roadmap.application.RoadmapViews.TaskView;
import com.devforge.roadmap.domain.RoadmapPhaseType;
import com.devforge.roadmap.domain.RoadmapStatus;
import com.devforge.roadmap.domain.RoadmapTask;
import com.devforge.roadmap.domain.TaskPriority;
import com.devforge.roadmap.domain.TaskScope;
import com.devforge.roadmap.domain.TaskStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class RoadmapDtos {

    private RoadmapDtos() {
    }

    @Schema(description = "All fields optional. Without a refinement a fresh roadmap is generated.")
    public record GenerateRoadmapRequest(
            @Schema(nullable = true, description = "Defaults to the idea's estimated duration.")
            ProjectDuration timeframe,
            @Schema(nullable = true, description = "Hours available per week (1-80, default 10).")
            Integer hoursPerWeek,
            @Schema(nullable = true, description = "How to change the current roadmap.")
            @Size(max = RoadmapService.MAX_REFINEMENT) String refinement) {
    }

    @Schema(description = "Omitted fields are unchanged. dependsOn replaces all dependencies.")
    public record UpdateTaskRequest(
            @Schema(nullable = true) @Size(max = RoadmapTask.MAX_TITLE) String title,
            @Schema(nullable = true) @Size(max = RoadmapTask.MAX_DESCRIPTION) String description,
            @Schema(nullable = true) Integer effortHours,
            @Schema(nullable = true) TaskPriority priority,
            @Schema(nullable = true) TaskStatus status,
            @Schema(nullable = true) TaskScope scope,
            @Schema(nullable = true) List<@Size(max = RoadmapTask.MAX_CRITERION) String> acceptanceCriteria,
            @Schema(nullable = true) List<UUID> dependsOn,
            @NotNull Long version) {
    }

    public record NewTaskRequest(
            @NotNull UUID phaseId,
            @NotBlank @Size(max = RoadmapTask.MAX_TITLE) String title,
            @Schema(nullable = true) @Size(max = RoadmapTask.MAX_DESCRIPTION) String description,
            @Schema(nullable = true) Integer effortHours,
            @Schema(nullable = true) TaskPriority priority,
            @Schema(nullable = true) TaskScope scope,
            @Schema(nullable = true) List<@Size(max = RoadmapTask.MAX_CRITERION) String> acceptanceCriteria) {
    }

    @Schema(description = "The complete new order of the phase; ids from other phases move those tasks here.")
    public record ReorderRequest(@NotNull @Size(max = 200) List<@NotNull UUID> taskIds) {
    }

    public record ProgressResponse(int doneTasks, int totalTasks, int mvpDone, int mvpTotal, int effortDone,
            int effortTotal, @Schema(description = "0-100, weighted by effort.") int percent) {

        static ProgressResponse from(Progress p) {
            return new ProgressResponse(p.doneTasks(), p.totalTasks(), p.mvpDone(), p.mvpTotal(), p.effortDone(),
                    p.effortTotal(), p.percent());
        }
    }

    public record TaskResponse(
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
            @Schema(nullable = true) Instant completedAt,
            long version) {

        static TaskResponse from(TaskView t) {
            return new TaskResponse(t.id(), t.phaseId(), t.title(), t.description(), t.effortHours(), t.priority(),
                    t.status(), t.scope(), t.acceptanceCriteria(), t.dependsOn(), t.position(), t.custom(),
                    t.completedAt(), t.version());
        }
    }

    public record PhaseResponse(UUID id, RoadmapPhaseType phase, String summary, List<TaskResponse> tasks,
            ProgressResponse progress) {

        static PhaseResponse from(PhaseView p) {
            return new PhaseResponse(p.id(), p.phase(), p.summary(),
                    p.tasks().stream().map(TaskResponse::from).toList(), ProgressResponse.from(p.progress()));
        }
    }

    @Schema(description = "A roadmap version. Poll while status is PENDING or RUNNING; phases are empty until "
            + "it succeeded.")
    public record RoadmapResponse(
            UUID id,
            UUID ideaId,
            int versionNo,
            boolean current,
            RoadmapStatus status,
            ProjectDuration timeframe,
            int hoursPerWeek,
            int budgetHours,
            @Schema(nullable = true) String refinement,
            @Schema(nullable = true) String summary,
            List<String> assumptions,
            List<PhaseResponse> phases,
            ProgressResponse progress,
            @Schema(nullable = true) String errorCode,
            @Schema(nullable = true) String errorMessage,
            Instant createdAt,
            @Schema(nullable = true) Instant completedAt) {

        static RoadmapResponse from(RoadmapView v) {
            return new RoadmapResponse(v.id(), v.ideaId(), v.versionNo(), v.current(), v.status(), v.timeframe(),
                    v.hoursPerWeek(), v.budgetHours(), v.refinement(), v.summary(), v.assumptions(),
                    v.phases().stream().map(PhaseResponse::from).toList(), ProgressResponse.from(v.progress()),
                    v.errorCode(), v.errorMessage(), v.createdAt(), v.completedAt());
        }
    }

    public record RoadmapVersionResponse(
            UUID id,
            int versionNo,
            boolean current,
            RoadmapStatus status,
            ProjectDuration timeframe,
            int hoursPerWeek,
            @Schema(nullable = true) String refinement,
            Instant createdAt,
            @Schema(nullable = true) Instant completedAt) {

        static RoadmapVersionResponse from(RoadmapVersionView v) {
            return new RoadmapVersionResponse(v.id(), v.versionNo(), v.current(), v.status(), v.timeframe(),
                    v.hoursPerWeek(), v.refinement(), v.createdAt(), v.completedAt());
        }
    }

    public record RoadmapOptionsResponse(
            List<OptionResponse> phases,
            List<OptionResponse> priorities,
            List<OptionResponse> statuses,
            List<OptionResponse> scopes,
            List<OptionResponse> timeframes,
            int defaultHoursPerWeek) {
    }
}
