package com.devforge.explore.application;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.devforge.ai.AiException;
import com.devforge.ai.AiGateway;
import com.devforge.ai.AiProperties;
import com.devforge.ai.usage.UsageService;
import com.devforge.common.ratelimit.RateLimiter;
import com.devforge.common.text.TextSanitizer;
import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;
import com.devforge.common.web.FieldValidationException;
import com.devforge.discovery.application.DiscoveryJobConfig;
import com.devforge.discovery.application.DiscoveryService;
import com.devforge.discovery.application.DiscoveryView;
import com.devforge.explore.application.ExplorationContent.Comparison;
import com.devforge.explore.application.ExplorationContent.StackExperiment;
import com.devforge.explore.application.ExplorationContent.StackInput;
import com.devforge.explore.application.ExplorationViews.ExplorationSummaryView;
import com.devforge.explore.application.ExplorationViews.ExplorationView;
import com.devforge.explore.application.ExplorationViews.IdeaRef;
import com.devforge.explore.domain.ExplorationKind;
import com.devforge.explore.domain.ExplorationStatus;
import com.devforge.explore.domain.ProjectExploration;
import com.devforge.explore.infra.ProjectExplorationRepository;
import com.devforge.idea.application.IdeaService;

import tools.jackson.databind.json.JsonMapper;

/**
 * Starts explorations (fast-failing checks first, then an asynchronous job), serves results and
 * history, and turns a stack from a stack experiment into a new idea variant.
 */
@Service
public class ExplorationService {

    public static final int MIN_COMPARE = 2;
    public static final int MAX_COMPARE = 3;
    public static final int MAX_STACKS = 3;
    public static final int MAX_STACK_TECHNOLOGIES = 8;
    public static final int MAX_TECHNOLOGY_NAME = 40;
    private static final EnumSet<ExplorationStatus> ACTIVE =
            EnumSet.of(ExplorationStatus.PENDING, ExplorationStatus.RUNNING);

    private static final Map<String, String> ERROR_MESSAGES = Map.of(
            ErrorCode.AI_INVALID_OUTPUT.name(), AiException.invalidOutput().getMessage(),
            ErrorCode.AI_REFUSED.name(), AiException.refused().getMessage(),
            ErrorCode.AI_PROVIDER_UNAVAILABLE.name(), AiException.unavailable().getMessage(),
            ErrorCode.AI_PROVIDER_NOT_CONFIGURED.name(), AiException.notConfigured().getMessage(),
            ErrorCode.AI_BUDGET_EXCEEDED.name(), AiException.budgetExceeded().getMessage(),
            ErrorCode.JOB_INTERRUPTED.name(), "This was interrupted by a server restart. Please run it again.",
            ErrorCode.NOT_FOUND.name(), "An idea was deleted before the analysis could run.");

    private final ProjectExplorationRepository explorations;
    private final ExplorationWorker worker;
    private final IdeaService ideaService;
    private final DiscoveryService discoveryService;
    private final AiGateway gateway;
    private final UsageService usage;
    private final RateLimiter rateLimiter;
    private final AiProperties.Limits limits;
    private final TaskExecutor executor;
    private final TransactionTemplate transaction;
    private final JsonMapper jsonMapper;

    public ExplorationService(ProjectExplorationRepository explorations, ExplorationWorker worker,
            IdeaService ideaService, DiscoveryService discoveryService, AiGateway gateway, UsageService usage,
            RateLimiter rateLimiter, AiProperties properties,
            @Qualifier(DiscoveryJobConfig.EXECUTOR) TaskExecutor executor, TransactionTemplate transaction,
            JsonMapper jsonMapper) {
        this.explorations = explorations;
        this.worker = worker;
        this.ideaService = ideaService;
        this.discoveryService = discoveryService;
        this.gateway = gateway;
        this.usage = usage;
        this.rateLimiter = rateLimiter;
        this.limits = properties.limits();
        this.executor = executor;
        this.transaction = transaction;
        this.jsonMapper = jsonMapper;
    }

    /** Compares two or three of the user's ideas. */
    public ExplorationView compare(UUID userId, List<UUID> ideaIds) {
        if (ideaIds.size() < MIN_COMPARE || ideaIds.size() > MAX_COMPARE) {
            throw new FieldValidationException("ideaIds",
                    "must contain between " + MIN_COMPARE + " and " + MAX_COMPARE + " ideas");
        }
        if (new HashSet<>(ideaIds).size() != ideaIds.size()) {
            throw new FieldValidationException("ideaIds", "must not contain the same idea twice");
        }
        ideaIds.forEach(id -> requireIdea(userId, id));
        return submit(new ProjectExploration(userId, ExplorationKind.COMPARISON, ideaIds, null));
    }

    public ExplorationView architectureChallenge(UUID userId, UUID ideaId) {
        requireIdea(userId, ideaId);
        return submit(new ProjectExploration(userId, ExplorationKind.ARCHITECTURE_CHALLENGE, List.of(ideaId), null));
    }

    /** Compares two or three stacks for the idea; without stacks the model suggests three. */
    public ExplorationView stackExperiment(UUID userId, UUID ideaId, @Nullable List<List<String>> stacks) {
        requireIdea(userId, ideaId);
        List<List<String>> cleaned = cleanStacks(stacks);
        return submit(new ProjectExploration(userId, ExplorationKind.STACK_EXPERIMENT, List.of(ideaId),
                jsonMapper.writeValueAsString(new StackInput(cleaned))));
    }

    public ExplorationView get(UUID userId, UUID explorationId) {
        return toView(find(userId, explorationId));
    }

    /** Explorations involving the idea, newest first. */
    public List<ExplorationSummaryView> forIdea(UUID userId, UUID ideaId, @Nullable ExplorationKind kind) {
        requireIdea(userId, ideaId);
        List<ProjectExploration> found = kind == null ? explorations.findForIdea(userId, ideaId)
                : explorations.findForIdea(userId, ideaId, kind);
        Map<UUID, String> titles = ideaService.titles(userId,
                found.stream().flatMap(e -> e.getIdeaIds().stream()).distinct().toList());
        return found.stream()
                .map(e -> new ExplorationSummaryView(e.getId(), e.getKind(), e.getStatus(), refs(e, titles),
                        e.getCreatedAt(), e.getCompletedAt()))
                .toList();
    }

    public void delete(UUID userId, UUID explorationId) {
        transaction.executeWithoutResult(status -> {
            ProjectExploration exploration = find(userId, explorationId);
            if (exploration.isActive()) {
                throw new ApiException(ErrorCode.JOB_RUNNING, "This analysis is still running. Delete it afterwards.");
            }
            explorations.delete(exploration);
        });
    }

    /**
     * "Adopt this stack": generates alternative versions of the idea built with the chosen stack
     * (a VARIANT discovery request).
     */
    public DiscoveryView adoptStack(UUID userId, UUID explorationId, String stackKey) {
        ProjectExploration exploration = find(userId, explorationId);
        if (exploration.getKind() != ExplorationKind.STACK_EXPERIMENT
                || exploration.getStatus() != ExplorationStatus.SUCCEEDED) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Only finished stack experiments can be adopted.");
        }
        StackOutput.StackOption stack = content(exploration, StackExperiment.class).result().stacks().stream()
                .filter(s -> ExplorationValidators.key(s.key()).equals(ExplorationValidators.key(stackKey)))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("Stack"));
        if (exploration.getIdeaIds().isEmpty()) {
            throw ApiException.notFound("Idea");
        }
        String instruction = "Rebuild this idea with this technology stack: "
                + String.join(", ", stack.technologies()) + ". Keep the core problem and audience.";
        return discoveryService.variants(userId, exploration.getIdeaIds().getFirst(),
                TextSanitizer.singleLine(instruction, DiscoveryService.MAX_REFINEMENT));
    }

    private ExplorationView submit(ProjectExploration exploration) {
        UUID userId = exploration.getUserId();
        if (!gateway.isConfigured()) {
            throw AiException.notConfigured();
        }
        if (explorations.countByUserIdAndStatusIn(userId, ACTIVE) >= limits.maxConcurrentJobsPerUser()) {
            throw new ApiException(ErrorCode.TOO_MANY_JOBS,
                    "You already have analyses running. Wait for them to finish.");
        }
        if (usage.budgetExceeded(userId)) {
            throw AiException.budgetExceeded();
        }
        rateLimiter.consume("explore", userId.toString(), limits.explorePerHour(), Duration.ofHours(1));
        transaction.executeWithoutResult(status -> explorations.save(exploration));
        try {
            executor.execute(() -> worker.run(exploration.getId()));
        } catch (TaskRejectedException e) {
            worker.fail(exploration.getId(), ErrorCode.AI_PROVIDER_UNAVAILABLE);
            throw AiException.unavailable();
        }
        return get(userId, exploration.getId());
    }

    private ExplorationView toView(ProjectExploration e) {
        Map<UUID, String> titles = ideaService.titles(e.getUserId(), e.getIdeaIds());
        boolean done = e.getStatus() == ExplorationStatus.SUCCEEDED;
        List<List<String>> requested = e.getKind() == ExplorationKind.STACK_EXPERIMENT && e.getInputJson() != null
                ? jsonMapper.readValue(e.getInputJson(), StackInput.class).stacks() : List.of();
        return new ExplorationView(e.getId(), e.getKind(), e.getStatus(), refs(e, titles), requested,
                done && e.getKind() == ExplorationKind.COMPARISON ? content(e, Comparison.class) : null,
                done && e.getKind() == ExplorationKind.ARCHITECTURE_CHALLENGE ? content(e, ArchitectureOutput.class)
                        : null,
                done && e.getKind() == ExplorationKind.STACK_EXPERIMENT ? content(e, StackExperiment.class) : null,
                e.getErrorCode(),
                e.getErrorCode() == null ? null
                        : ERROR_MESSAGES.getOrDefault(e.getErrorCode(), "Something went wrong. Please try again."),
                e.getCreatedAt(), e.getCompletedAt());
    }

    private <T> T content(ProjectExploration e, Class<T> type) {
        return jsonMapper.readValue(e.getContentJson(), type);
    }

    private static List<IdeaRef> refs(ProjectExploration e, Map<UUID, String> titles) {
        return e.getIdeaIds().stream()
                .filter(titles::containsKey)
                .map(id -> new IdeaRef(id, titles.get(id)))
                .toList();
    }

    private ProjectExploration find(UUID userId, UUID explorationId) {
        return explorations.findByIdAndUserId(explorationId, userId)
                .orElseThrow(() -> ApiException.notFound("Exploration"));
    }

    private void requireIdea(UUID userId, UUID ideaId) {
        if (ideaService.find(userId, ideaId).isEmpty()) {
            throw ApiException.notFound("Idea");
        }
    }

    static List<List<String>> cleanStacks(@Nullable List<List<String>> stacks) {
        if (stacks == null || stacks.isEmpty()) {
            return List.of();
        }
        List<List<String>> cleaned = new ArrayList<>();
        for (List<String> stack : stacks) {
            List<String> technologies = stack == null ? List.of() : stack.stream()
                    .map(t -> TextSanitizer.singleLine(t, MAX_TECHNOLOGY_NAME))
                    .filter(t -> t != null && !t.isBlank())
                    .distinct()
                    .collect(Collectors.toList());
            if (technologies.isEmpty() || technologies.size() > MAX_STACK_TECHNOLOGIES) {
                throw new FieldValidationException("stacks",
                        "each stack needs between 1 and " + MAX_STACK_TECHNOLOGIES + " technologies");
            }
            cleaned.add(technologies);
        }
        if (cleaned.size() < 2 || cleaned.size() > MAX_STACKS) {
            throw new FieldValidationException("stacks", "give 2 or 3 stacks, or none to get suggestions");
        }
        return cleaned;
    }
}
