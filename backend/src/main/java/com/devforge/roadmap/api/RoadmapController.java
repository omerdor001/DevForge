package com.devforge.roadmap.api;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.common.security.AuthenticatedUser;
import com.devforge.profile.api.ProfileDtos.OptionResponse;
import com.devforge.roadmap.api.RoadmapDtos.GenerateRoadmapRequest;
import com.devforge.roadmap.api.RoadmapDtos.GitHubExportRequest;
import com.devforge.roadmap.api.RoadmapDtos.GitHubExportResponse;
import com.devforge.roadmap.api.RoadmapDtos.NewTaskRequest;
import com.devforge.roadmap.api.RoadmapDtos.ReorderRequest;
import com.devforge.roadmap.api.RoadmapDtos.RoadmapOptionsResponse;
import com.devforge.roadmap.api.RoadmapDtos.RoadmapResponse;
import com.devforge.roadmap.api.RoadmapDtos.RoadmapVersionResponse;
import com.devforge.roadmap.api.RoadmapDtos.UpdateTaskRequest;
import com.devforge.roadmap.application.RoadmapExportService;
import com.devforge.roadmap.application.RoadmapExportService.MarkdownExport;
import com.devforge.roadmap.application.RoadmapService;
import com.devforge.roadmap.application.RoadmapTaskService;
import com.devforge.roadmap.application.RoadmapViews.GenerateCommand;
import com.devforge.roadmap.application.RoadmapViews.NewTask;
import com.devforge.roadmap.application.RoadmapViews.TaskUpdate;
import com.devforge.roadmap.domain.RoadmapBudget;
import com.devforge.roadmap.domain.RoadmapPhaseType;
import com.devforge.roadmap.domain.TaskPriority;
import com.devforge.roadmap.domain.TaskScope;
import com.devforge.roadmap.domain.TaskStatus;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Roadmaps")
public class RoadmapController {

    private final RoadmapService roadmapService;
    private final RoadmapTaskService taskService;
    private final RoadmapExportService exportService;

    public RoadmapController(RoadmapService roadmapService, RoadmapTaskService taskService,
            RoadmapExportService exportService) {
        this.roadmapService = roadmapService;
        this.taskService = taskService;
        this.exportService = exportService;
    }

    @PostMapping("/ideas/{ideaId}/roadmaps")
    @Operation(summary = "Generate or refine the idea's roadmap", description = "Returns 202 with a PENDING "
            + "roadmap version; poll GET /roadmaps/{id}. It becomes current when it succeeds. 409 JOB_RUNNING "
            + "while another version of this idea is generating.")
    public ResponseEntity<RoadmapResponse> generate(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID ideaId, @Valid @RequestBody(required = false) GenerateRoadmapRequest body) {
        GenerateCommand command = body == null ? new GenerateCommand(null, null, null)
                : new GenerateCommand(body.timeframe(), body.hoursPerWeek(), body.refinement());
        RoadmapResponse response = RoadmapResponse.from(roadmapService.generate(user.id(), ideaId, command));
        return ResponseEntity.accepted().location(URI.create("/api/v1/roadmaps/" + response.id())).body(response);
    }

    @GetMapping("/ideas/{ideaId}/roadmap")
    @Operation(summary = "The idea's current roadmap", description = "404 until a roadmap has succeeded.")
    public RoadmapResponse current(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID ideaId) {
        return RoadmapResponse.from(roadmapService.current(user.id(), ideaId));
    }

    @GetMapping("/ideas/{ideaId}/roadmaps")
    @Operation(summary = "Roadmap versions of the idea, newest first")
    public List<RoadmapVersionResponse> versions(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID ideaId) {
        return roadmapService.versions(user.id(), ideaId).stream().map(RoadmapVersionResponse::from).toList();
    }

    @GetMapping("/roadmaps/options")
    @Operation(summary = "Labels for phases, priorities, statuses, scopes and timeframes")
    public RoadmapOptionsResponse options() {
        return new RoadmapOptionsResponse(
                OptionResponse.of(RoadmapPhaseType.class),
                OptionResponse.of(TaskPriority.class),
                OptionResponse.of(TaskStatus.class),
                OptionResponse.of(TaskScope.class),
                OptionResponse.of(ProjectDuration.class),
                RoadmapBudget.DEFAULT_HOURS_PER_WEEK,
                exportService.gitHubConfigured());
    }

    @GetMapping(value = "/roadmaps/{roadmapId}/export/markdown", produces = "text/markdown")
    @Operation(summary = "Download the roadmap as a Markdown checklist",
            description = "Includes progress, the calendar estimate, dependencies and acceptance criteria.")
    public ResponseEntity<String> exportMarkdown(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID roadmapId) {
        MarkdownExport export = exportService.markdown(user.id(), roadmapId);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "markdown", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(export.filename()).build().toString())
                .body(export.content());
    }

    @PostMapping("/roadmaps/{roadmapId}/export/github")
    @Operation(summary = "Create a GitHub issue for every open task",
            description = "Tasks that already have an issue in the repository are skipped, so it can be run "
                    + "again after adding tasks or after a failure. 503 GITHUB_NOT_CONFIGURED without "
                    + "GITHUB_TOKEN; 502 GITHUB_EXPORT_FAILED when GitHub refuses (the message says why). "
                    + "10 exports per hour.")
    public GitHubExportResponse exportGitHub(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID roadmapId, @Valid @RequestBody GitHubExportRequest body) {
        return GitHubExportResponse.from(exportService.toGitHub(user.id(), roadmapId, body.repository()));
    }

    @GetMapping("/roadmaps/{roadmapId}")
    @Operation(summary = "A roadmap version: status, phases, tasks and progress")
    public RoadmapResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID roadmapId) {
        return RoadmapResponse.from(roadmapService.get(user.id(), roadmapId));
    }

    @PostMapping("/roadmaps/{roadmapId}/tasks")
    @Operation(summary = "Add a custom task at the end of a phase", description = "Returns the updated roadmap.")
    public RoadmapResponse addTask(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID roadmapId,
            @Valid @RequestBody NewTaskRequest body) {
        return RoadmapResponse.from(taskService.add(user.id(), roadmapId, new NewTask(body.phaseId(), body.title(),
                body.description(), body.effortHours(), body.priority(), body.scope(), body.acceptanceCriteria())));
    }

    @PutMapping("/roadmaps/{roadmapId}/phases/{phaseId}/order")
    @Operation(summary = "Reorder a phase, optionally moving tasks into it", description = "Returns the updated "
            + "roadmap.")
    public RoadmapResponse reorder(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID roadmapId,
            @PathVariable UUID phaseId, @Valid @RequestBody ReorderRequest body) {
        return RoadmapResponse.from(taskService.reorder(user.id(), roadmapId, phaseId, body.taskIds()));
    }

    @PatchMapping("/tasks/{taskId}")
    @Operation(summary = "Edit a task or change its status", description = "Requires the task's current "
            + "`version`; DONE records the completion time. Returns the updated roadmap.")
    public RoadmapResponse updateTask(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID taskId,
            @Valid @RequestBody UpdateTaskRequest body) {
        return RoadmapResponse.from(taskService.update(user.id(), taskId, new TaskUpdate(body.title(),
                body.description(), body.effortHours(), body.priority(), body.status(), body.scope(),
                body.acceptanceCriteria(), body.dependsOn(), body.version())));
    }

    @DeleteMapping("/tasks/{taskId}")
    @Operation(summary = "Delete a task", description = "Returns the updated roadmap.")
    public RoadmapResponse deleteTask(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID taskId) {
        return RoadmapResponse.from(taskService.delete(user.id(), taskId));
    }
}
