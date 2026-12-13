package com.devforge.roadmap.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.profile.api.ProfileDtos.OptionResponse;
import com.devforge.roadmap.application.RoadmapExportService.ExportedIssue;
import com.devforge.roadmap.application.RoadmapExportService.GitHubExport;
import com.devforge.roadmap.application.RoadmapSchedule;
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

    @Schema(description = "Calendar estimate for the open tasks, worked through in roadmap order at the "
            + "roadmap's weekly hours from startsOn (today, UTC). Done and skipped tasks take no time.")
    public record ScheduleResponse(
            LocalDate startsOn,
            @Schema(nullable = true, description = "Null when no open task is left.") LocalDate finish,
            int remainingHours,
            List<PhaseEstimateResponse> phases,
            List<TaskEstimateResponse> tasks) {

        static ScheduleResponse from(RoadmapSchedule s) {
            return new ScheduleResponse(s.startsOn(), s.finish(), s.remainingHours(),
                    s.phases().stream().map(p -> new PhaseEstimateResponse(p.phaseId(), p.finish())).toList(),
                    s.tasks().stream().map(t -> new TaskEstimateResponse(t.taskId(), t.finish())).toList());
        }
    }

    public record PhaseEstimateResponse(UUID phaseId,
            @Schema(nullable = true, description = "Null when the phase has no open task.") LocalDate finish) {
    }

    public record TaskEstimateResponse(UUID taskId, LocalDate finish) {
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
            @Schema(nullable = true) Instant completedAt,
            @Schema(nullable = true, description = "Present once the roadmap has succeeded.")
            ScheduleResponse schedule) {

        static RoadmapResponse from(RoadmapView v) {
            return new RoadmapResponse(v.id(), v.ideaId(), v.versionNo(), v.current(), v.status(), v.timeframe(),
                    v.hoursPerWeek(), v.budgetHours(), v.refinement(), v.summary(), v.assumptions(),
                    v.phases().stream().map(PhaseResponse::from).toList(), ProgressResponse.from(v.progress()),
                    v.errorCode(), v.errorMessage(), v.createdAt(), v.completedAt(),
                    v.schedule() == null ? null : ScheduleResponse.from(v.schedule()));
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
            int defaultHoursPerWeek,
            @Schema(description = "Whether GITHUB_TOKEN is set, so roadmaps can be exported as GitHub issues.")
            boolean githubExportEnabled) {
    }

    public record GitHubExportRequest(
            @Schema(description = "Target repository as owner/name.", example = "octocat/hello-world")
            @NotBlank @Size(max = 140) String repository) {
    }

    public record ExportedIssueResponse(UUID taskId, String title, int number, String url) {

        static ExportedIssueResponse from(ExportedIssue issue) {
            return new ExportedIssueResponse(issue.taskId(), issue.title(), issue.number(), issue.url());
        }
    }

    public record GitHubExportResponse(
            String repository,
            @Schema(description = "Issues created by this export.") List<ExportedIssueResponse> created,
            @Schema(description = "Open tasks that already had an issue in this repository.")
            List<ExportedIssueResponse> existing,
            @Schema(description = "Done or skipped tasks, which are not exported.") int skipped) {

        static GitHubExportResponse from(GitHubExport export) {
            return new GitHubExportResponse(export.repository(),
                    export.created().stream().map(ExportedIssueResponse::from).toList(),
                    export.existing().stream().map(ExportedIssueResponse::from).toList(), export.skipped());
        }
    }
}
