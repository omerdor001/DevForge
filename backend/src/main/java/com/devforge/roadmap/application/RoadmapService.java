package com.devforge.roadmap.application;

import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.devforge.ai.AiException;
import com.devforge.ai.AiGateway;
import com.devforge.ai.AiProperties;
import com.devforge.ai.usage.UsageService;
import com.devforge.common.domain.ProjectDuration;
import com.devforge.common.ratelimit.RateLimiter;
import com.devforge.common.text.TextSanitizer;
import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;
import com.devforge.common.web.FieldValidationException;
import com.devforge.discovery.application.DiscoveryJobConfig;
import com.devforge.idea.application.IdeaService;
import com.devforge.idea.application.IdeaViews.IdeaDetailView;
import com.devforge.roadmap.application.RoadmapViews.GenerateCommand;
import com.devforge.roadmap.application.RoadmapViews.RoadmapVersionView;
import com.devforge.roadmap.application.RoadmapViews.RoadmapView;
import com.devforge.roadmap.domain.ProjectRoadmap;
import com.devforge.roadmap.domain.RoadmapBudget;
import com.devforge.roadmap.domain.RoadmapStatus;
import com.devforge.roadmap.infra.ProjectRoadmapRepository;

/**
 * Starts roadmap generation (fast-failing checks first, then an asynchronous job) and serves
 * roadmaps and their version history.
 */
@Service
public class RoadmapService {

    public static final int MAX_REFINEMENT = 500;
    private static final EnumSet<RoadmapStatus> ACTIVE = EnumSet.of(RoadmapStatus.PENDING, RoadmapStatus.RUNNING);

    private final ProjectRoadmapRepository roadmaps;
    private final RoadmapReader reader;
    private final RoadmapWorker worker;
    private final IdeaService ideaService;
    private final AiGateway gateway;
    private final UsageService usage;
    private final RateLimiter rateLimiter;
    private final AiProperties.Limits limits;
    private final TaskExecutor executor;
    private final TransactionTemplate transaction;

    public RoadmapService(ProjectRoadmapRepository roadmaps, RoadmapReader reader, RoadmapWorker worker,
            IdeaService ideaService, AiGateway gateway, UsageService usage, RateLimiter rateLimiter,
            AiProperties properties, @Qualifier(DiscoveryJobConfig.EXECUTOR) TaskExecutor executor,
            TransactionTemplate transaction) {
        this.roadmaps = roadmaps;
        this.reader = reader;
        this.worker = worker;
        this.ideaService = ideaService;
        this.gateway = gateway;
        this.usage = usage;
        this.rateLimiter = rateLimiter;
        this.limits = properties.limits();
        this.executor = executor;
        this.transaction = transaction;
    }

    /**
     * Starts a new roadmap version for the idea. With a refinement, the current roadmap is revised;
     * otherwise a fresh roadmap is generated. Defaults: the idea's own duration and
     * {@value RoadmapBudget#DEFAULT_HOURS_PER_WEEK} hours per week.
     */
    public RoadmapView generate(UUID userId, UUID ideaId, GenerateCommand command) {
        IdeaDetailView idea = ideaService.find(userId, ideaId).orElseThrow(() -> ApiException.notFound("Idea"));
        int hoursPerWeek = command.hoursPerWeek() == null ? RoadmapBudget.DEFAULT_HOURS_PER_WEEK
                : command.hoursPerWeek();
        if (hoursPerWeek < RoadmapBudget.MIN_HOURS_PER_WEEK || hoursPerWeek > RoadmapBudget.MAX_HOURS_PER_WEEK) {
            throw new FieldValidationException("hoursPerWeek", "must be between "
                    + RoadmapBudget.MIN_HOURS_PER_WEEK + " and " + RoadmapBudget.MAX_HOURS_PER_WEEK);
        }
        String refinement = TextSanitizer.multiLine(command.refinement(), MAX_REFINEMENT);
        if (refinement != null && refinement.isBlank()) {
            refinement = null;
        }
        ProjectDuration timeframe = command.timeframe() == null ? idea.summary().duration() : command.timeframe();

        if (!gateway.isConfigured()) {
            throw AiException.notConfigured();
        }
        if (refinement != null && roadmaps.findByIdeaIdAndUserIdAndCurrentTrue(ideaId, userId).isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "There is no roadmap to refine yet.");
        }
        if (roadmaps.existsByIdeaIdAndStatusIn(ideaId, ACTIVE)) {
            throw new ApiException(ErrorCode.JOB_RUNNING, "A roadmap for this idea is already being generated.");
        }
        if (roadmaps.countByUserIdAndStatusIn(userId, ACTIVE) >= limits.maxConcurrentJobsPerUser()) {
            throw new ApiException(ErrorCode.TOO_MANY_JOBS,
                    "You already have roadmaps being generated. Wait for them to finish.");
        }
        if (usage.budgetExceeded(userId)) {
            throw AiException.budgetExceeded();
        }
        rateLimiter.consume("roadmap", userId.toString(), limits.roadmapPerHour(), Duration.ofHours(1));

        String finalRefinement = refinement;
        ProjectRoadmap roadmap = transaction.execute(status -> roadmaps.save(new ProjectRoadmap(ideaId, userId,
                roadmaps.maxVersionNo(ideaId) + 1, timeframe, hoursPerWeek, finalRefinement)));
        try {
            executor.execute(() -> worker.run(roadmap.getId()));
        } catch (TaskRejectedException e) {
            worker.fail(roadmap.getId(), ErrorCode.AI_PROVIDER_UNAVAILABLE);
            throw AiException.unavailable();
        }
        return get(userId, roadmap.getId());
    }

    /** Any version of a roadmap of the user; poll this while it is PENDING or RUNNING. */
    public RoadmapView get(UUID userId, UUID roadmapId) {
        return reader.read(roadmaps.findByIdAndUserId(roadmapId, userId)
                .orElseThrow(() -> ApiException.notFound("Roadmap")));
    }

    /** The idea's current (latest successful) roadmap. */
    public RoadmapView current(UUID userId, UUID ideaId) {
        return reader.read(roadmaps.findByIdeaIdAndUserIdAndCurrentTrue(ideaId, userId)
                .orElseThrow(() -> ApiException.notFound("Roadmap")));
    }

    /** The idea's current roadmap, if one has succeeded (used as mentor context). */
    public java.util.Optional<RoadmapView> findCurrent(UUID userId, UUID ideaId) {
        return roadmaps.findByIdeaIdAndUserIdAndCurrentTrue(ideaId, userId).map(reader::read);
    }

    /** All versions of the idea's roadmap, newest first (including running and failed ones). */
    public List<RoadmapVersionView> versions(UUID userId, UUID ideaId) {
        if (ideaService.find(userId, ideaId).isEmpty()) {
            throw ApiException.notFound("Idea");
        }
        return roadmaps.findByIdeaIdAndUserIdOrderByVersionNoDesc(ideaId, userId).stream()
                .map(r -> new RoadmapVersionView(r.getId(), r.getVersionNo(), r.isCurrent(), r.getStatus(),
                        r.getTimeframe(), r.getHoursPerWeek(), r.getRefinementText(), r.getCreatedAt(),
                        r.getCompletedAt()))
                .toList();
    }
}
