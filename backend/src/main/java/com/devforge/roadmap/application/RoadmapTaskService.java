package com.devforge.roadmap.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;
import com.devforge.common.web.FieldValidationException;
import com.devforge.roadmap.application.RoadmapViews.NewTask;
import com.devforge.roadmap.application.RoadmapViews.RoadmapView;
import com.devforge.roadmap.application.RoadmapViews.TaskUpdate;
import com.devforge.roadmap.domain.ProjectRoadmap;
import com.devforge.roadmap.domain.RoadmapPhase;
import com.devforge.roadmap.domain.RoadmapStatus;
import com.devforge.roadmap.domain.RoadmapTask;
import com.devforge.roadmap.domain.TaskGraph;
import com.devforge.roadmap.domain.TaskPriority;
import com.devforge.roadmap.domain.TaskScope;
import com.devforge.roadmap.infra.ProjectRoadmapRepository;
import com.devforge.roadmap.infra.RoadmapPhaseRepository;
import com.devforge.roadmap.infra.RoadmapTaskRepository;

/**
 * Edits the tasks of a user's current roadmap. Every operation returns the whole updated roadmap,
 * so the client can replace its copy (progress included) in one step.
 */
@Service
public class RoadmapTaskService {

    static final int DEFAULT_CUSTOM_EFFORT = 2;
    static final int MAX_TASKS_PER_ROADMAP = 150;

    private final ProjectRoadmapRepository roadmaps;
    private final RoadmapPhaseRepository phases;
    private final RoadmapTaskRepository tasks;
    private final RoadmapReader reader;
    private final Clock clock;

    public RoadmapTaskService(ProjectRoadmapRepository roadmaps, RoadmapPhaseRepository phases,
            RoadmapTaskRepository tasks, RoadmapReader reader, Clock clock) {
        this.roadmaps = roadmaps;
        this.phases = phases;
        this.tasks = tasks;
        this.reader = reader;
        this.clock = clock;
    }

    /** Applies a partial update; {@code version} must match (optimistic locking). */
    @Transactional
    public RoadmapView update(UUID userId, UUID taskId, TaskUpdate update) {
        RoadmapTask task = tasks.findById(taskId).orElseThrow(() -> ApiException.notFound("Task"));
        ProjectRoadmap roadmap = editable(userId, task.getRoadmapId());
        if (task.getVersion() != update.version()) {
            throw new ApiException(ErrorCode.CONFLICT_VERSION, "This task was changed elsewhere. Reload and try again.");
        }

        String title = update.title() == null ? task.getTitle() : requiredTitle(update.title());
        String description = update.description() == null ? task.getDescription()
                : RoadmapWorker.text(update.description(), RoadmapTask.MAX_DESCRIPTION);
        int effort = update.effortHours() == null ? task.getEffortHours() : effort(update.effortHours());
        String criteria = update.acceptanceCriteria() == null ? task.getAcceptanceCriteriaJson()
                : reader.criteriaJson(criteria(update.acceptanceCriteria()));
        task.edit(title, description, effort,
                update.priority() == null ? task.getPriority() : update.priority(),
                update.scope() == null ? task.getScope() : update.scope(),
                criteria);
        if (update.status() != null) {
            task.changeStatus(update.status(), clock.instant());
        }
        if (update.dependsOn() != null) {
            task.replaceDependencies(checkedDependencies(roadmap.getId(), task, update.dependsOn()));
        }
        tasks.saveAndFlush(task);
        return reader.read(roadmap);
    }

    /** Adds a custom task at the end of a phase. */
    @Transactional
    public RoadmapView add(UUID userId, UUID roadmapId, NewTask command) {
        ProjectRoadmap roadmap = editable(userId, roadmapId);
        RoadmapPhase phase = phaseOf(roadmap, command.phaseId());
        List<RoadmapTask> all = tasks.findByRoadmapIdOrderByPositionAsc(roadmapId);
        if (all.size() >= MAX_TASKS_PER_ROADMAP) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "A roadmap can have at most " + MAX_TASKS_PER_ROADMAP + " tasks.");
        }
        int position = (int) all.stream().filter(t -> t.getPhaseId().equals(phase.getId())).count();
        RoadmapTask task = new RoadmapTask(UUID.randomUUID(), roadmapId, phase.getId(), requiredTitle(command.title()),
                command.description() == null ? ""
                        : RoadmapWorker.text(command.description(), RoadmapTask.MAX_DESCRIPTION),
                command.effortHours() == null ? DEFAULT_CUSTOM_EFFORT : effort(command.effortHours()),
                command.priority() == null ? TaskPriority.MEDIUM : command.priority(),
                command.scope() == null ? TaskScope.OPTIONAL : command.scope(),
                reader.criteriaJson(command.acceptanceCriteria() == null ? List.of()
                        : criteria(command.acceptanceCriteria())),
                position, true);
        tasks.saveAndFlush(task);
        return reader.read(roadmap);
    }

    /** Deletes a task; dependencies on it are removed and its phase is renumbered. */
    @Transactional
    public RoadmapView delete(UUID userId, UUID taskId) {
        RoadmapTask task = tasks.findById(taskId).orElseThrow(() -> ApiException.notFound("Task"));
        ProjectRoadmap roadmap = editable(userId, task.getRoadmapId());
        UUID phaseId = task.getPhaseId();
        // Drop dependencies on the task explicitly so managed entities stay consistent with the database.
        tasks.findByRoadmapIdOrderByPositionAsc(roadmap.getId()).stream()
                .filter(t -> t.getDependsOn().contains(taskId))
                .forEach(t -> {
                    Set<UUID> deps = new HashSet<>(t.getDependsOn());
                    deps.remove(taskId);
                    t.replaceDependencies(deps);
                });
        tasks.delete(task);
        tasks.flush();
        renumber(tasks.findByPhaseIdOrderByPositionAsc(phaseId), phaseId);
        tasks.flush();
        return reader.read(roadmap);
    }

    /**
     * Sets the complete order of a phase. {@code taskIds} must contain every task currently in the
     * phase; ids of tasks from other phases move those tasks here (their old phases are renumbered).
     */
    @Transactional
    public RoadmapView reorder(UUID userId, UUID roadmapId, UUID phaseId, List<UUID> taskIds) {
        ProjectRoadmap roadmap = editable(userId, roadmapId);
        RoadmapPhase target = phaseOf(roadmap, phaseId);
        Map<UUID, RoadmapTask> byId = tasks.findByRoadmapIdOrderByPositionAsc(roadmapId).stream()
                .collect(Collectors.toMap(RoadmapTask::getId, Function.identity()));
        Set<UUID> requested = new LinkedHashSet<>(taskIds);
        if (requested.size() != taskIds.size()) {
            throw new FieldValidationException("taskIds", "must not contain duplicates");
        }
        for (UUID id : requested) {
            if (!byId.containsKey(id)) {
                throw new FieldValidationException("taskIds", "contains a task that is not in this roadmap");
            }
        }
        for (RoadmapTask task : byId.values()) {
            if (task.getPhaseId().equals(target.getId()) && !requested.contains(task.getId())) {
                throw new FieldValidationException("taskIds", "must include every task of the phase");
            }
        }

        Set<UUID> sourcePhases = new HashSet<>();
        int position = 0;
        for (UUID id : requested) {
            RoadmapTask task = byId.get(id);
            if (!task.getPhaseId().equals(target.getId())) {
                sourcePhases.add(task.getPhaseId());
            }
            task.moveTo(target.getId(), position++);
        }
        for (UUID source : sourcePhases) {
            List<RoadmapTask> remaining = byId.values().stream()
                    .filter(t -> t.getPhaseId().equals(source))
                    .sorted(java.util.Comparator.comparingInt(RoadmapTask::getPosition))
                    .toList();
            renumber(remaining, source);
        }
        tasks.flush();
        return reader.read(roadmap);
    }

    private static void renumber(List<RoadmapTask> ordered, UUID phaseId) {
        int position = 0;
        for (RoadmapTask task : ordered) {
            task.moveTo(phaseId, position++);
        }
    }

    private Set<UUID> checkedDependencies(UUID roadmapId, RoadmapTask task, List<UUID> requested) {
        List<RoadmapTask> all = tasks.findByRoadmapIdOrderByPositionAsc(roadmapId);
        Map<UUID, RoadmapTask> byId = all.stream().collect(Collectors.toMap(RoadmapTask::getId, Function.identity()));
        Set<UUID> deps = new LinkedHashSet<>(requested);
        for (UUID dep : deps) {
            if (dep.equals(task.getId())) {
                throw new FieldValidationException("dependsOn", "a task cannot depend on itself");
            }
            if (!byId.containsKey(dep)) {
                throw new FieldValidationException("dependsOn", "contains a task that is not in this roadmap");
            }
        }
        Map<UUID, Set<UUID>> edges = new HashMap<>();
        for (RoadmapTask t : all) {
            edges.put(t.getId(), t.getId().equals(task.getId()) ? deps : new HashSet<>(t.getDependsOn()));
        }
        TaskGraph.findCycle(edges).ifPresent(cycle -> {
            List<String> titles = new ArrayList<>();
            cycle.forEach(id -> titles.add("\"" + byId.get(id).getTitle() + "\""));
            throw new FieldValidationException("dependsOn", "would create a cycle: " + String.join(" → ", titles));
        });
        return deps;
    }

    private ProjectRoadmap editable(UUID userId, UUID roadmapId) {
        ProjectRoadmap roadmap = roadmaps.findByIdAndUserId(roadmapId, userId)
                .orElseThrow(() -> ApiException.notFound("Roadmap"));
        if (roadmap.getStatus() != RoadmapStatus.SUCCEEDED || !roadmap.isCurrent()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Only the current roadmap can be edited. Previous versions are read-only.");
        }
        return roadmap;
    }

    private RoadmapPhase phaseOf(ProjectRoadmap roadmap, UUID phaseId) {
        return phases.findById(phaseId)
                .filter(p -> p.getRoadmapId().equals(roadmap.getId()))
                .orElseThrow(() -> ApiException.notFound("Phase"));
    }

    private static String requiredTitle(String value) {
        String title = RoadmapWorker.line(value, RoadmapTask.MAX_TITLE);
        if (title.isBlank()) {
            throw new FieldValidationException("title", "must not be blank");
        }
        return title;
    }

    private static int effort(int hours) {
        if (hours < 0 || hours > RoadmapTask.MAX_EFFORT) {
            throw new FieldValidationException("effortHours", "must be between 0 and " + RoadmapTask.MAX_EFFORT);
        }
        return hours;
    }

    private static List<String> criteria(List<String> values) {
        if (values.size() > RoadmapTask.MAX_CRITERIA) {
            throw new FieldValidationException("acceptanceCriteria",
                    "must have at most " + RoadmapTask.MAX_CRITERIA + " items");
        }
        return RoadmapWorker.criteria(values);
    }
}
