package com.devforge.roadmap.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.ai.AiException;
import com.devforge.common.web.ErrorCode;
import com.devforge.roadmap.application.RoadmapViews.PhaseView;
import com.devforge.roadmap.application.RoadmapViews.Progress;
import com.devforge.roadmap.application.RoadmapViews.RoadmapView;
import com.devforge.roadmap.application.RoadmapViews.TaskView;
import com.devforge.roadmap.domain.ProjectRoadmap;
import com.devforge.roadmap.domain.RoadmapPhase;
import com.devforge.roadmap.domain.RoadmapStatus;
import com.devforge.roadmap.domain.RoadmapTask;
import com.devforge.roadmap.infra.RoadmapPhaseRepository;
import com.devforge.roadmap.infra.RoadmapTaskRepository;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Assembles the full {@link RoadmapView} (phases, ordered tasks, progress) of a roadmap. */
@Component
public class RoadmapReader {

    private static final TypeReference<List<String>> STRINGS = new TypeReference<>() { };

    private static final Map<String, String> ERROR_MESSAGES = Map.of(
            ErrorCode.AI_INVALID_OUTPUT.name(), AiException.invalidOutput().getMessage(),
            ErrorCode.AI_REFUSED.name(), AiException.refused().getMessage(),
            ErrorCode.AI_PROVIDER_UNAVAILABLE.name(), AiException.unavailable().getMessage(),
            ErrorCode.AI_PROVIDER_NOT_CONFIGURED.name(), AiException.notConfigured().getMessage(),
            ErrorCode.AI_BUDGET_EXCEEDED.name(), AiException.budgetExceeded().getMessage(),
            ErrorCode.JOB_INTERRUPTED.name(), "Generation was interrupted by a server restart. Please run it again.",
            ErrorCode.NOT_FOUND.name(), "The idea was deleted before the roadmap could be generated.");

    private final RoadmapPhaseRepository phases;
    private final RoadmapTaskRepository tasks;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public RoadmapReader(RoadmapPhaseRepository phases, RoadmapTaskRepository tasks, JsonMapper jsonMapper,
            Clock clock) {
        this.phases = phases;
        this.tasks = tasks;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public RoadmapView read(ProjectRoadmap roadmap) {
        List<RoadmapPhase> phaseList = phases.findByRoadmapIdOrderByPositionAsc(roadmap.getId());
        Map<UUID, List<TaskView>> tasksByPhase = tasks.findByRoadmapIdOrderByPositionAsc(roadmap.getId()).stream()
                .map(this::toView)
                .collect(Collectors.groupingBy(TaskView::phaseId));
        List<PhaseView> phaseViews = new ArrayList<>();
        List<TaskView> all = new ArrayList<>();
        for (RoadmapPhase phase : phaseList) {
            List<TaskView> phaseTasks = tasksByPhase.getOrDefault(phase.getId(), List.of()).stream()
                    .sorted(Comparator.comparingInt(TaskView::position))
                    .toList();
            all.addAll(phaseTasks);
            phaseViews.add(new PhaseView(phase.getId(), phase.getPhase(), phase.getSummary(), phaseTasks,
                    Progress.of(phaseTasks)));
        }
        return new RoadmapView(roadmap.getId(), roadmap.getIdeaId(), roadmap.getVersionNo(), roadmap.isCurrent(),
                roadmap.getStatus(), roadmap.getTimeframe(), roadmap.getHoursPerWeek(), roadmap.budgetHours(),
                roadmap.getRefinementText(), roadmap.getSummary(),
                roadmap.getAssumptionsJson() == null ? List.of()
                        : jsonMapper.readValue(roadmap.getAssumptionsJson(), STRINGS),
                phaseViews, Progress.of(all), roadmap.getErrorCode(),
                roadmap.getErrorCode() == null ? null
                        : ERROR_MESSAGES.getOrDefault(roadmap.getErrorCode(), "Something went wrong. Please try again."),
                roadmap.getCreatedAt(), roadmap.getCompletedAt(),
                roadmap.getStatus() == RoadmapStatus.SUCCEEDED
                        ? RoadmapSchedule.of(phaseViews, roadmap.getHoursPerWeek(), LocalDate.now(clock))
                        : null);
    }

    TaskView toView(RoadmapTask t) {
        return new TaskView(t.getId(), t.getPhaseId(), t.getTitle(), t.getDescription(), t.getEffortHours(),
                t.getPriority(), t.getStatus(), t.getScope(), criteria(t.getAcceptanceCriteriaJson()),
                t.getDependsOn().stream().sorted().toList(), t.getPosition(), t.isCustom(), t.getCompletedAt(),
                t.getVersion());
    }

    List<String> criteria(String json) {
        return json == null ? List.of() : jsonMapper.readValue(json, STRINGS);
    }

    String criteriaJson(List<String> criteria) {
        return jsonMapper.writeValueAsString(criteria);
    }
}
