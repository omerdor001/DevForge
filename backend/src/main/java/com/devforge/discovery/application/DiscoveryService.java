package com.devforge.discovery.application;

import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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
import com.devforge.discovery.application.DiscoveryOutput.Interpretation;
import com.devforge.discovery.domain.DiscoveryMode;
import com.devforge.discovery.domain.DiscoveryRequest;
import com.devforge.discovery.domain.DiscoveryStatus;
import com.devforge.discovery.domain.SearchFilters;
import com.devforge.discovery.domain.WizardConfig;
import com.devforge.discovery.infra.DiscoveryRequestRepository;
import com.devforge.idea.application.IdeaService;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Accepts discovery requests (search, generate, surprise, refine) and hands them to the
 * asynchronous {@link DiscoveryWorker}. All checks that can fail fast (configuration, rate limit,
 * budget, concurrent jobs) run here so the client gets an immediate, specific error.
 */
@Service
public class DiscoveryService {

    public static final int MAX_QUERY = 1000;
    public static final int MAX_REFINEMENT = 500;
    static final int HISTORY_TITLES = 5;

    private static final Map<String, String> ERROR_MESSAGES = Map.of(
            ErrorCode.AI_INVALID_OUTPUT.name(), AiException.invalidOutput().getMessage(),
            ErrorCode.AI_REFUSED.name(), AiException.refused().getMessage(),
            ErrorCode.AI_PROVIDER_UNAVAILABLE.name(), AiException.unavailable().getMessage(),
            ErrorCode.AI_PROVIDER_NOT_CONFIGURED.name(), AiException.notConfigured().getMessage(),
            ErrorCode.AI_BUDGET_EXCEEDED.name(), AiException.budgetExceeded().getMessage(),
            ErrorCode.JOB_INTERRUPTED.name(), "This request was interrupted by a server restart. Please run it again.",
            ErrorCode.NOT_FOUND.name(), "The idea was deleted before alternatives could be generated.");

    private final DiscoveryRequestRepository requests;
    private final DiscoveryWorker worker;
    private final IdeaService ideaService;
    private final AiGateway gateway;
    private final UsageService usage;
    private final RateLimiter rateLimiter;
    private final AiProperties.Limits limits;
    private final TaskExecutor executor;
    private final TransactionTemplate transaction;
    private final JsonMapper jsonMapper;

    public DiscoveryService(DiscoveryRequestRepository requests, DiscoveryWorker worker, IdeaService ideaService,
            AiGateway gateway, UsageService usage, RateLimiter rateLimiter, AiProperties properties,
            @Qualifier(DiscoveryJobConfig.EXECUTOR) TaskExecutor executor, TransactionTemplate transaction,
            JsonMapper jsonMapper) {
        this.requests = requests;
        this.worker = worker;
        this.ideaService = ideaService;
        this.gateway = gateway;
        this.usage = usage;
        this.rateLimiter = rateLimiter;
        this.limits = properties.limits();
        this.executor = executor;
        this.transaction = transaction;
        this.jsonMapper = jsonMapper;
    }

    public DiscoveryView search(UUID userId, String query, @Nullable SearchFilters filters) {
        String cleaned = requireText(TextSanitizer.multiLine(query, MAX_QUERY), "query");
        return submit(new DiscoveryRequest(userId, DiscoveryMode.SEARCH, null, null, cleaned, null,
                toJson(filters == null ? SearchFilters.none() : filters), null));
    }

    public DiscoveryView generate(UUID userId, WizardConfig config) {
        WizardConfig cleaned = new WizardConfig(config.difficulty(), config.duration(), config.projectType(),
                config.technologyPreference(), config.complexity(), config.teamSize(), config.orientation(),
                config.mustInclude(), TextSanitizer.multiLine(config.freeText(), MAX_QUERY));
        return submit(new DiscoveryRequest(userId, DiscoveryMode.GENERATE, null, null, null, null, null,
                toJson(cleaned)));
    }

    public DiscoveryView surprise(UUID userId) {
        return submit(new DiscoveryRequest(userId, DiscoveryMode.SURPRISE, null, null, null, null, null, null));
    }

    /** "Generate alternative versions" of one of the user's ideas, optionally steered by an instruction. */
    public DiscoveryView variants(UUID userId, UUID ideaId, @Nullable String instruction) {
        if (ideaService.find(userId, ideaId).isEmpty()) {
            throw ApiException.notFound("Idea");
        }
        String cleaned = TextSanitizer.multiLine(instruction, MAX_REFINEMENT);
        return submit(new DiscoveryRequest(userId, DiscoveryMode.VARIANT, null, ideaId,
                cleaned == null || cleaned.isBlank() ? null : cleaned, null, null, null));
    }

    /**
     * Creates a child request that keeps the parent's inputs (optionally with new search filters)
     * and adds a refinement instruction. The parent must have succeeded.
     */
    public DiscoveryView refine(UUID userId, UUID parentId, String instruction, @Nullable SearchFilters filters) {
        String cleaned = requireText(TextSanitizer.multiLine(instruction, MAX_REFINEMENT), "instruction");
        DiscoveryRequest parent = requests.findByIdAndUserId(parentId, userId)
                .orElseThrow(() -> ApiException.notFound("Discovery request"));
        if (parent.getStatus() != DiscoveryStatus.SUCCEEDED) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Only completed results can be refined.");
        }
        String filtersJson = filters != null && parent.getMode() == DiscoveryMode.SEARCH
                ? toJson(filters) : parent.getFiltersJson();
        return submit(new DiscoveryRequest(userId, parent.getMode(), parent.getId(), parent.getParentIdeaId(),
                parent.getQueryText(), cleaned, filtersJson, parent.getWizardConfigJson()));
    }

    public DiscoveryView get(UUID userId, UUID id) {
        DiscoveryRequest request = requests.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Discovery request"));
        return toView(request);
    }

    /** The user's searches and generations, newest first, optionally of one mode. */
    public Page<DiscoveryHistoryItem> history(UUID userId, @Nullable DiscoveryMode mode, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
        Page<DiscoveryRequest> found = mode == null ? requests.findByUserId(userId, pageable)
                : requests.findByUserIdAndMode(userId, mode, pageable);
        Map<UUID, List<String>> titles = ideaService.titlesByDiscoveryRequest(
                found.getContent().stream().map(DiscoveryRequest::getId).toList());
        Map<UUID, String> parentTitles = ideaService.titles(userId, found.getContent().stream()
                .map(DiscoveryRequest::getParentIdeaId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        return found.map(r -> {
            List<String> ideaTitles = titles.getOrDefault(r.getId(), List.of());
            return new DiscoveryHistoryItem(r.getId(), r.getMode(), r.getStatus(), r.getParentId(),
                    r.getParentIdeaId(), r.getParentIdeaId() == null ? null : parentTitles.get(r.getParentIdeaId()),
                    r.getQueryText(), r.getRefinementText(), ideaTitles.size(),
                    ideaTitles.stream().limit(HISTORY_TITLES).toList(), r.getCreatedAt(), r.getCompletedAt());
        });
    }

    /**
     * Removes a history entry together with the ideas it produced, except ideas the user saved,
     * which stay in the library. Running requests cannot be deleted.
     */
    public void delete(UUID userId, UUID id) {
        transaction.executeWithoutResult(status -> {
            DiscoveryRequest request = requests.findByIdAndUserId(id, userId)
                    .orElseThrow(() -> ApiException.notFound("Discovery request"));
            if (request.getStatus() == DiscoveryStatus.PENDING || request.getStatus() == DiscoveryStatus.RUNNING) {
                throw new ApiException(ErrorCode.JOB_RUNNING,
                        "This request is still running. Delete it after it has finished.");
            }
            ideaService.detachSavedIdeas(userId, id);
            requests.delete(request);
        });
    }

    private DiscoveryView submit(DiscoveryRequest request) {
        UUID userId = request.getUserId();
        if (!gateway.isConfigured()) {
            throw AiException.notConfigured();
        }
        long active = requests.countByUserIdAndStatusIn(userId,
                EnumSet.of(DiscoveryStatus.PENDING, DiscoveryStatus.RUNNING));
        if (active >= limits.maxConcurrentJobsPerUser()) {
            throw new ApiException(ErrorCode.TOO_MANY_JOBS,
                    "You already have discovery requests running. Wait for them to finish.");
        }
        if (usage.budgetExceeded(userId)) {
            throw AiException.budgetExceeded();
        }
        rateLimiter.consume("discovery", userId.toString(), limits.discoveryPerHour(), Duration.ofHours(1));

        transaction.executeWithoutResult(status -> requests.save(request));
        try {
            executor.execute(() -> worker.run(request.getId()));
        } catch (TaskRejectedException e) {
            worker.failRejected(request.getId());
            throw AiException.unavailable();
        }
        return get(userId, request.getId());
    }

    private DiscoveryView toView(DiscoveryRequest r) {
        return new DiscoveryView(r.getId(), r.getMode(), r.getStatus(), r.getParentId(), r.getParentIdeaId(),
                r.getQueryText(),
                r.getRefinementText(),
                fromJson(r.getFiltersJson(), SearchFilters.class),
                fromJson(r.getWizardConfigJson(), WizardConfig.class),
                fromJson(r.getInterpretationJson(), Interpretation.class),
                r.getAssumptionsJson() == null ? List.of()
                        : jsonMapper.readValue(r.getAssumptionsJson(), new TypeReference<List<String>>() { }),
                r.getStatus() == DiscoveryStatus.SUCCEEDED
                        ? ideaService.listForDiscoveryRequest(r.getUserId(), r.getId()) : List.of(),
                r.getErrorCode(),
                r.getErrorCode() == null ? null
                        : ERROR_MESSAGES.getOrDefault(r.getErrorCode(), "Something went wrong. Please try again."),
                r.getCreatedAt(),
                r.getCompletedAt());
    }

    private String toJson(Object value) {
        return value == null ? null : jsonMapper.writeValueAsString(value);
    }

    private <T> @Nullable T fromJson(@Nullable String json, Class<T> type) {
        return json == null ? null : jsonMapper.readValue(json, type);
    }

    private static String requireText(@Nullable String value, String field) {
        if (value == null || value.isBlank()) {
            throw new FieldValidationException(field, "must not be blank");
        }
        return value;
    }
}
