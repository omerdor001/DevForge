package com.devforge.roadmap.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.devforge.ai.AiGateway;
import com.devforge.ai.StructuredCall;
import com.devforge.ai.provider.ModelTier;
import com.devforge.common.text.TextSanitizer;
import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;
import com.devforge.idea.application.IdeaService;
import com.devforge.idea.application.IdeaViews.IdeaDetailView;
import com.devforge.library.application.LibraryService;
import com.devforge.profile.application.ProfileService;
import com.devforge.profile.application.ProfileSummaryBuilder;
import com.devforge.roadmap.application.RoadmapOutput.PhaseOutput;
import com.devforge.roadmap.application.RoadmapOutput.TaskOutput;
import com.devforge.roadmap.application.RoadmapPromptBuilder.PreviousTask;
import com.devforge.roadmap.application.RoadmapPromptBuilder.Prompt;
import com.devforge.roadmap.application.RoadmapPromptBuilder.PromptInput;
import com.devforge.roadmap.domain.ProjectRoadmap;
import com.devforge.roadmap.domain.RoadmapPhase;
import com.devforge.roadmap.domain.RoadmapTask;
import com.devforge.roadmap.domain.TaskStatus;
import com.devforge.roadmap.infra.ProjectRoadmapRepository;
import com.devforge.roadmap.infra.RoadmapPhaseRepository;
import com.devforge.roadmap.infra.RoadmapTaskRepository;

import tools.jackson.databind.json.JsonMapper;

/**
 * Executes one roadmap generation: prompt, model call through {@link AiGateway}, then one
 * transaction that persists phases, tasks and dependencies, makes the new version current, carries
 * over finished tasks from the previous version, and moves the project to PLANNED.
 */
@Component
public class RoadmapWorker {

    private static final Logger log = LoggerFactory.getLogger(RoadmapWorker.class);
    static final int MAX_OUTPUT_TOKENS = 16_000;
    private static final int MAX_ASSUMPTION = 300;

    private final ProjectRoadmapRepository roadmaps;
    private final RoadmapPhaseRepository phases;
    private final RoadmapTaskRepository tasks;
    private final RoadmapPromptBuilder promptBuilder;
    private final RoadmapReader reader;
    private final AiGateway gateway;
    private final IdeaService ideaService;
    private final ProfileService profileService;
    private final LibraryService libraryService;
    private final TransactionTemplate transaction;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public RoadmapWorker(ProjectRoadmapRepository roadmaps, RoadmapPhaseRepository phases,
            RoadmapTaskRepository tasks, RoadmapPromptBuilder promptBuilder, RoadmapReader reader,
            AiGateway gateway, IdeaService ideaService, ProfileService profileService,
            LibraryService libraryService, TransactionTemplate transaction, JsonMapper jsonMapper, Clock clock) {
        this.roadmaps = roadmaps;
        this.phases = phases;
        this.tasks = tasks;
        this.promptBuilder = promptBuilder;
        this.reader = reader;
        this.gateway = gateway;
        this.ideaService = ideaService;
        this.profileService = profileService;
        this.libraryService = libraryService;
        this.transaction = transaction;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    public void run(UUID roadmapId) {
        ProjectRoadmap roadmap = roadmaps.findById(roadmapId).orElse(null);
        if (roadmap == null) {
            return;
        }
        UUID userId = roadmap.getUserId();
        try {
            IdeaDetailView idea = ideaService.find(userId, roadmap.getIdeaId())
                    .orElseThrow(() -> ApiException.notFound("Idea"));
            ProjectRoadmap previous = roadmaps.findByIdeaIdAndUserIdAndCurrentTrue(roadmap.getIdeaId(), userId)
                    .orElse(null);
            Prompt prompt = promptBuilder.build(new PromptInput(idea, roadmap.getTimeframe(),
                    roadmap.getHoursPerWeek(), roadmap.getRefinementText(),
                    roadmap.getRefinementText() == null || previous == null ? List.of() : previousTasks(previous),
                    profileService.find(userId).map(ProfileSummaryBuilder::build).orElse(null)));
            String promptId = RoadmapPromptBuilder.FAMILY + "." + prompt.part();
            transaction.executeWithoutResult(status -> roadmaps.findById(roadmapId)
                    .ifPresent(r -> r.start(promptId, promptBuilder.version())));

            AiGateway.Result<RoadmapOutput> result = gateway.generate(new StructuredCall<>(userId, promptId,
                    promptId, promptBuilder.version(), prompt.messages(), RoadmapOutput.class, ModelTier.STANDARD,
                    MAX_OUTPUT_TOKENS, new RoadmapOutputValidator(roadmap.budgetHours()), roadmapId));

            transaction.executeWithoutResult(status -> persist(roadmapId, result.value(), result.model()));
        } catch (ApiException e) {
            fail(roadmapId, e.code());
        } catch (RuntimeException e) {
            log.error("Roadmap job {} failed unexpectedly", roadmapId, e);
            fail(roadmapId, ErrorCode.INTERNAL_ERROR);
        }
    }

    public void fail(UUID roadmapId, ErrorCode code) {
        transaction.executeWithoutResult(status -> roadmaps.findById(roadmapId)
                .ifPresent(r -> r.fail(code.name(), clock.instant())));
    }

    private List<PreviousTask> previousTasks(ProjectRoadmap previous) {
        return reader.read(previous).phases().stream()
                .flatMap(p -> p.tasks().stream().map(t -> new PreviousTask(p.phase().name(), t.title(),
                        t.status().name(), t.scope().name())))
                .toList();
    }

    private void persist(UUID roadmapId, RoadmapOutput output, String model) {
        ProjectRoadmap roadmap = roadmaps.findById(roadmapId).orElseThrow();
        Instant now = clock.instant();

        // Finished work survives regeneration when the new roadmap keeps the task's title.
        Map<String, Instant> finished = new HashMap<>();
        roadmaps.findByIdeaIdAndUserIdAndCurrentTrue(roadmap.getIdeaId(), roadmap.getUserId()).ifPresent(old -> {
            tasks.findByRoadmapIdOrderByPositionAsc(old.getId()).stream()
                    .filter(t -> t.getStatus() == TaskStatus.DONE)
                    .forEach(t -> finished.put(titleKey(t.getTitle()),
                            t.getCompletedAt() == null ? now : t.getCompletedAt()));
            old.retire();
            roadmaps.saveAndFlush(old);
        });

        Map<String, UUID> idsByKey = new HashMap<>();
        output.phases().forEach(p -> p.tasks().forEach(
                t -> idsByKey.put(RoadmapOutputValidator.normalizeKey(t.key()), UUID.randomUUID())));

        List<RoadmapPhase> newPhases = new ArrayList<>();
        List<RoadmapTask> newTasks = new ArrayList<>();
        List<PhaseOutput> ordered = output.phases().stream()
                .sorted(Comparator.comparing(PhaseOutput::phase))
                .toList();
        for (PhaseOutput phaseOutput : ordered) {
            RoadmapPhase phase = new RoadmapPhase(roadmapId, phaseOutput.phase(), text(phaseOutput.summary(), 1000));
            newPhases.add(phase);
            int position = 0;
            for (TaskOutput t : phaseOutput.tasks()) {
                String title = line(t.title(), RoadmapTask.MAX_TITLE);
                RoadmapTask task = new RoadmapTask(idsByKey.get(RoadmapOutputValidator.normalizeKey(t.key())),
                        roadmapId, phase.getId(), title.isEmpty() ? "Untitled task" : title,
                        text(t.description(), RoadmapTask.MAX_DESCRIPTION), t.effortHours(), t.priority(),
                        t.scope(), reader.criteriaJson(criteria(t.acceptanceCriteria())), position++, false);
                Set<UUID> deps = new HashSet<>();
                t.dependsOn().forEach(key -> {
                    UUID target = idsByKey.get(RoadmapOutputValidator.normalizeKey(key));
                    if (target != null && !target.equals(task.getId())) {
                        deps.add(target);
                    }
                });
                task.replaceDependencies(deps);
                Instant completedAt = finished.get(titleKey(task.getTitle()));
                if (completedAt != null) {
                    task.changeStatus(TaskStatus.DONE, completedAt);
                }
                newTasks.add(task);
            }
        }
        phases.saveAll(newPhases);
        phases.flush();
        tasks.saveAll(newTasks);

        List<String> assumptions = output.assumptions().stream()
                .map(a -> line(a, MAX_ASSUMPTION))
                .filter(a -> !a.isEmpty())
                .toList();
        roadmap.succeed(text(output.summary(), 2000), jsonMapper.writeValueAsString(assumptions), model, now);
        libraryService.markPlanned(roadmap.getUserId(), roadmap.getIdeaId());
    }

    static List<String> criteria(List<String> values) {
        return values.stream()
                .map(v -> line(v, RoadmapTask.MAX_CRITERION))
                .filter(v -> !v.isEmpty())
                .limit(RoadmapTask.MAX_CRITERIA)
                .toList();
    }

    static String titleKey(String title) {
        return title.strip().toLowerCase(Locale.ROOT);
    }

    static String line(String value, int max) {
        String cleaned = TextSanitizer.singleLine(value, max);
        return cleaned == null ? "" : cleaned;
    }

    static String text(String value, int max) {
        String cleaned = TextSanitizer.multiLine(value, max);
        return cleaned == null ? "" : cleaned;
    }
}
