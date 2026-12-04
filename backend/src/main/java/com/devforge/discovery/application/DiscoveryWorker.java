package com.devforge.discovery.application;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.devforge.ai.AiGateway;
import com.devforge.ai.StructuredCall;
import com.devforge.ai.provider.ModelTier;
import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;
import com.devforge.discovery.application.DiscoveryOutput.IdeaOutput;
import com.devforge.discovery.application.DiscoveryPromptBuilder.Prompt;
import com.devforge.discovery.application.DiscoveryPromptBuilder.PromptInput;
import com.devforge.discovery.domain.DiscoveryMode;
import com.devforge.discovery.domain.DiscoveryRequest;
import com.devforge.discovery.domain.SearchFilters;
import com.devforge.discovery.domain.WizardConfig;
import com.devforge.discovery.infra.DiscoveryRequestRepository;
import com.devforge.idea.application.IdeaService;
import com.devforge.idea.application.IdeaViews.IdeaDetailView;
import com.devforge.idea.application.IdeaViews.NewIdea;
import com.devforge.idea.application.IdeaViews.NewTechnology;
import com.devforge.idea.domain.IdeaDetails;
import com.devforge.idea.domain.IdeaFeature;
import com.devforge.profile.application.ProfileService;
import com.devforge.profile.application.ProfileSummaryBuilder;

import tools.jackson.databind.json.JsonMapper;

/**
 * Executes one discovery request: builds the prompt, calls the model through {@link AiGateway},
 * and persists the validated ideas together with the request's outcome in one transaction.
 */
@Component
public class DiscoveryWorker {

    private static final Logger log = LoggerFactory.getLogger(DiscoveryWorker.class);
    static final int MAX_OUTPUT_TOKENS = 16_000;

    private final DiscoveryRequestRepository requests;
    private final DiscoveryPromptBuilder promptBuilder;
    private final AiGateway gateway;
    private final IdeaService ideaService;
    private final ProfileService profileService;
    private final TransactionTemplate transaction;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public DiscoveryWorker(DiscoveryRequestRepository requests, DiscoveryPromptBuilder promptBuilder,
            AiGateway gateway, IdeaService ideaService, ProfileService profileService,
            TransactionTemplate transaction, JsonMapper jsonMapper, Clock clock) {
        this.requests = requests;
        this.promptBuilder = promptBuilder;
        this.gateway = gateway;
        this.ideaService = ideaService;
        this.profileService = profileService;
        this.transaction = transaction;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    public void run(UUID requestId) {
        DiscoveryRequest request = requests.findById(requestId).orElse(null);
        if (request == null) {
            return;
        }
        UUID userId = request.getUserId();
        try {
            Prompt prompt = promptBuilder.build(toPromptInput(request));
            String promptId = DiscoveryPromptBuilder.FAMILY + "." + prompt.part();
            transaction.executeWithoutResult(status -> requests.findById(requestId)
                    .ifPresent(r -> r.start(promptId, promptBuilder.version())));

            AiGateway.Result<DiscoveryOutput> result = gateway.generate(new StructuredCall<>(
                    userId, promptId, promptId, promptBuilder.version(), prompt.messages(), DiscoveryOutput.class,
                    ModelTier.STANDARD, MAX_OUTPUT_TOKENS, new DiscoveryOutputValidator(prompt.expectations()),
                    requestId));

            DiscoveryOutput output = result.value();
            transaction.executeWithoutResult(status -> {
                ideaService.createAll(userId, requestId, request.getParentIdeaId(), toNewIdeas(output.ideas()));
                requests.findById(requestId).ifPresent(r -> r.succeed(
                        jsonMapper.writeValueAsString(output.interpretation()),
                        jsonMapper.writeValueAsString(output.assumptions()),
                        result.model(), clock.instant()));
            });
        } catch (ApiException e) {
            fail(requestId, e.code());
        } catch (RuntimeException e) {
            log.error("Discovery job {} failed unexpectedly", requestId, e);
            fail(requestId, ErrorCode.INTERNAL_ERROR);
        }
    }

    /** Called when the executor refuses the job (queue full). */
    public void failRejected(UUID requestId) {
        fail(requestId, ErrorCode.AI_PROVIDER_UNAVAILABLE);
    }

    private void fail(UUID requestId, ErrorCode code) {
        transaction.executeWithoutResult(status -> requests.findById(requestId)
                .ifPresent(r -> r.fail(code.name(), clock.instant())));
    }

    private PromptInput toPromptInput(DiscoveryRequest request) {
        String profile = profileService.find(request.getUserId()).map(ProfileSummaryBuilder::build).orElse(null);
        IdeaDetailView parentIdea = null;
        if (request.getMode() == DiscoveryMode.VARIANT) {
            // The idea may have been deleted after the request was accepted (parent_idea_id is then null).
            parentIdea = request.getParentIdeaId() == null ? null
                    : ideaService.find(request.getUserId(), request.getParentIdeaId()).orElse(null);
            if (parentIdea == null) {
                throw ApiException.notFound("Idea");
            }
        }
        return new PromptInput(
                request.getMode(),
                request.getQueryText(),
                request.getFiltersJson() == null ? null
                        : jsonMapper.readValue(request.getFiltersJson(), SearchFilters.class),
                request.getWizardConfigJson() == null ? null
                        : jsonMapper.readValue(request.getWizardConfigJson(), WizardConfig.class),
                request.getRefinementText(),
                request.getParentId() == null || request.getRefinementText() == null ? List.of()
                        : ideaService.listForDiscoveryRequest(request.getUserId(), request.getParentId()),
                parentIdea,
                profile);
    }

    /** Orders by the model's relevance rank and renumbers 1..n. */
    static List<NewIdea> toNewIdeas(List<IdeaOutput> ideas) {
        AtomicInteger rank = new AtomicInteger(1);
        return ideas.stream()
                .sorted(Comparator.comparing(IdeaOutput::relevanceRank))
                .map(idea -> new NewIdea(
                        rank.getAndIncrement(),
                        idea.title(),
                        idea.summary(),
                        idea.difficulty(),
                        idea.estimatedDuration(),
                        idea.estimatedHours(),
                        idea.projectType(),
                        idea.category(),
                        idea.complexity(),
                        idea.matchExplanation(),
                        new IdeaDetails(
                                idea.problemStatement(),
                                idea.targetAudience(),
                                idea.realWorldUseCase(),
                                idea.architectureOverview(),
                                idea.databaseRecommendations(),
                                idea.integrations().stream()
                                        .map(i -> new IdeaDetails.Integration(i.name(), i.purpose()))
                                        .toList(),
                                idea.alternatives().stream()
                                        .map(a -> new IdeaDetails.Alternative(a.name(), a.replaces(), a.tradeoff()))
                                        .toList(),
                                idea.difficultyRationale(),
                                idea.learningOutcomes(),
                                idea.challenges(),
                                idea.futureImprovements()),
                        idea.features().stream()
                                .map(f -> new IdeaFeature(f.title(), f.description(), f.mvp()))
                                .toList(),
                        idea.stack().stream()
                                .map(s -> new NewTechnology(s.name(), s.role(), s.reason()))
                                .toList()))
                .toList();
    }
}
