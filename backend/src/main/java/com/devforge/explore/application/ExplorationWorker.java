package com.devforge.explore.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.devforge.ai.AiGateway;
import com.devforge.ai.StructuredCall;
import com.devforge.ai.StructuredCall.OutputValidator;
import com.devforge.ai.provider.ChatMessage;
import com.devforge.ai.provider.ModelTier;
import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;
import com.devforge.explore.application.ExplorationContent.Comparison;
import com.devforge.explore.application.ExplorationContent.ComparedIdea;
import com.devforge.explore.application.ExplorationContent.StackExperiment;
import com.devforge.explore.application.ExplorationContent.StackInput;
import com.devforge.explore.domain.ProjectExploration;
import com.devforge.explore.infra.ProjectExplorationRepository;
import com.devforge.idea.application.IdeaService;
import com.devforge.idea.application.IdeaViews.IdeaDetailView;
import com.devforge.profile.application.ProfileService;
import com.devforge.profile.application.ProfileSummaryBuilder;

import tools.jackson.databind.json.JsonMapper;

/**
 * Executes one exploration: builds the prompt for its kind, calls the model through
 * {@link AiGateway} with that kind's validator, sanitises the result and stores it as content.
 */
@Component
public class ExplorationWorker {

    private static final Logger log = LoggerFactory.getLogger(ExplorationWorker.class);
    static final int MAX_OUTPUT_TOKENS = 12_000;
    static final List<String> IDEA_KEYS = List.of("A", "B", "C");

    private final ProjectExplorationRepository explorations;
    private final ExplorePromptBuilder prompts;
    private final AiGateway gateway;
    private final IdeaService ideaService;
    private final ProfileService profileService;
    private final TransactionTemplate transaction;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public ExplorationWorker(ProjectExplorationRepository explorations, ExplorePromptBuilder prompts,
            AiGateway gateway, IdeaService ideaService, ProfileService profileService,
            TransactionTemplate transaction, JsonMapper jsonMapper, Clock clock) {
        this.explorations = explorations;
        this.prompts = prompts;
        this.gateway = gateway;
        this.ideaService = ideaService;
        this.profileService = profileService;
        this.transaction = transaction;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    /** A prepared model call and how to turn its validated output into stored content. */
    private record Job<T>(String part, List<ChatMessage> messages, Class<T> type, OutputValidator<T> validator,
            java.util.function.Function<T, Object> toContent) {
    }

    public void run(UUID explorationId) {
        ProjectExploration exploration = explorations.findById(explorationId).orElse(null);
        if (exploration == null) {
            return;
        }
        UUID userId = exploration.getUserId();
        try {
            String profile = profileService.find(userId).map(ProfileSummaryBuilder::build).orElse(null);
            List<IdeaDetailView> ideas = new ArrayList<>();
            for (UUID ideaId : exploration.getIdeaIds()) {
                ideas.add(ideaService.find(userId, ideaId).orElseThrow(() -> ApiException.notFound("Idea")));
            }
            if (ideas.isEmpty()) {
                throw ApiException.notFound("Idea");
            }
            Job<?> job = switch (exploration.getKind()) {
                case COMPARISON -> comparisonJob(ideas, profile);
                case ARCHITECTURE_CHALLENGE -> new Job<>("architecture",
                        prompts.architecture(ideas.getFirst(), profile), ArchitectureOutput.class,
                        ExplorationValidators.architecture(), output -> output);
                case STACK_EXPERIMENT -> stackJob(exploration, ideas.getFirst(), profile);
            };
            execute(exploration, job);
        } catch (ApiException e) {
            fail(explorationId, e.code());
        } catch (RuntimeException e) {
            log.error("Exploration job {} failed unexpectedly", explorationId, e);
            fail(explorationId, ErrorCode.INTERNAL_ERROR);
        }
    }

    private <T> void execute(ProjectExploration exploration, Job<T> job) {
        UUID id = exploration.getId();
        String promptId = ExplorePromptBuilder.FAMILY + "." + job.part();
        transaction.executeWithoutResult(status -> explorations.findById(id)
                .ifPresent(e -> e.start(promptId, prompts.version())));
        AiGateway.Result<T> result = gateway.generate(new StructuredCall<>(exploration.getUserId(), promptId,
                promptId, prompts.version(), job.messages(), job.type(), ModelTier.STANDARD, MAX_OUTPUT_TOKENS,
                job.validator(), id));
        String content = jsonMapper.writeValueAsString(
                ExplorationContent.sanitize(jsonMapper.valueToTree(job.toContent().apply(result.value()))));
        transaction.executeWithoutResult(status -> explorations.findById(id)
                .ifPresent(e -> e.succeed(content, result.model(), clock.instant())));
    }

    private Job<CompareOutput> comparisonJob(List<IdeaDetailView> ideas, String profile) {
        List<String> keys = IDEA_KEYS.subList(0, ideas.size());
        List<ComparedIdea> snapshot = new ArrayList<>();
        for (int i = 0; i < ideas.size(); i++) {
            var s = ideas.get(i).summary();
            snapshot.add(new ComparedIdea(keys.get(i), s.id(), s.title(), s.summary(), s.difficulty(), s.duration(),
                    s.estimatedHours(), s.complexity(), s.mainTechnologies()));
        }
        return new Job<>("compare", prompts.compare(ideas, keys, profile), CompareOutput.class,
                ExplorationValidators.comparison(keys), output -> new Comparison(snapshot, output));
    }

    private Job<StackOutput> stackJob(ProjectExploration exploration, IdeaDetailView idea, String profile) {
        List<List<String>> requested = exploration.getInputJson() == null ? List.of()
                : jsonMapper.readValue(exploration.getInputJson(), StackInput.class).stacks();
        return new Job<>("stack", prompts.stacks(idea, requested, profile), StackOutput.class,
                ExplorationValidators.stacks(requested), output -> new StackExperiment(requested.isEmpty(), output));
    }

    public void fail(UUID explorationId, ErrorCode code) {
        transaction.executeWithoutResult(status -> explorations.findById(explorationId)
                .ifPresent(e -> e.fail(code.name(), clock.instant())));
    }
}
