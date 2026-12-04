package com.devforge.idea.application;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.common.text.TextSanitizer;
import com.devforge.common.web.ApiException;
import com.devforge.idea.application.IdeaViews.IdeaDetailView;
import com.devforge.idea.application.IdeaViews.IdeaSummaryView;
import com.devforge.idea.application.IdeaViews.IdeaTechnologyView;
import com.devforge.idea.application.IdeaViews.NewIdea;
import com.devforge.idea.application.IdeaViews.NewTechnology;
import com.devforge.idea.application.IdeaViews.SavedState;
import com.devforge.idea.domain.IdeaDetails;
import com.devforge.idea.domain.IdeaFeature;
import com.devforge.idea.domain.IdeaTechnology;
import com.devforge.idea.domain.ProjectIdea;
import com.devforge.idea.infra.ProjectIdeaRepository;
import com.devforge.profile.application.ProfileService;
import com.devforge.profile.application.ProfileViews.TechnologyView;
import com.devforge.profile.application.TechnologyCatalogService;
import com.devforge.profile.application.TechnologyCatalogService.NamedTechnology;
import com.devforge.profile.domain.Slugs;

import tools.jackson.databind.json.JsonMapper;

@Service
public class IdeaService {

    private static final int MAIN_TECHNOLOGIES = 6;

    private final ProjectIdeaRepository ideas;
    private final TechnologyCatalogService catalog;
    private final SavedStateLookup savedState;
    private final JsonMapper jsonMapper;

    public IdeaService(ProjectIdeaRepository ideas, TechnologyCatalogService catalog, SavedStateLookup savedState,
            JsonMapper jsonMapper) {
        this.ideas = ideas;
        this.catalog = catalog;
        this.savedState = savedState;
        this.jsonMapper = jsonMapper;
    }

    /**
     * Persists AI-generated ideas for a user. All text is sanitised (control characters removed,
     * whitespace normalised) and truncated to the column limits here, the single entry point for
     * idea content.
     */
    @Transactional
    public List<UUID> createAll(UUID userId, UUID discoveryRequestId, UUID parentIdeaId, List<NewIdea> newIdeas) {
        List<NamedTechnology> names = newIdeas.stream()
                .flatMap(idea -> idea.stack().stream())
                .map(t -> new NamedTechnology(line(t.name(), ProfileService.MAX_TECHNOLOGY_NAME),
                        t.role().catalogCategory()))
                .toList();
        Map<String, TechnologyView> resolved = catalog.resolveOrCreate(names);

        List<ProjectIdea> entities = new ArrayList<>();
        for (NewIdea idea : newIdeas) {
            Set<IdeaTechnology> stack = new HashSet<>();
            Set<String> seen = new HashSet<>();
            for (NewTechnology tech : idea.stack()) {
                TechnologyView technology =
                        resolved.get(Slugs.of(line(tech.name(), ProfileService.MAX_TECHNOLOGY_NAME)));
                if (technology != null && seen.add(technology.id() + ":" + tech.role())) {
                    stack.add(new IdeaTechnology(technology.id(), tech.role(), text(tech.reason(), 300)));
                }
            }
            List<IdeaFeature> features = idea.features().stream()
                    .map(f -> new IdeaFeature(line(f.title(), 120), text(f.description(), 1000), f.mvp()))
                    .toList();
            entities.add(new ProjectIdea(userId, discoveryRequestId, parentIdeaId, idea.rank(),
                    line(idea.title(), 120), text(idea.summary(), 500), idea.difficulty(), idea.duration(),
                    idea.estimatedHours(), idea.projectType(), line(idea.category(), 80), idea.complexity(),
                    text(idea.matchExplanation(), 1000), jsonMapper.writeValueAsString(sanitize(idea.details())),
                    features, stack));
        }
        return ideas.saveAll(entities).stream().map(ProjectIdea::getId).toList();
    }

    @Transactional(readOnly = true)
    public List<IdeaSummaryView> listForDiscoveryRequest(UUID userId, UUID discoveryRequestId) {
        return summaries(userId,
                ideas.findByDiscoveryRequestIdAndUserIdOrderByRankAsc(discoveryRequestId, userId));
    }

    /** The user's ideas, newest first ("Recent ideas"). */
    @Transactional(readOnly = true)
    public Page<IdeaSummaryView> listRecent(UUID userId, int page, int size) {
        Page<ProjectIdea> found = ideas.findByUserId(userId,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("rank"))));
        return new PageImpl<>(summaries(userId, found.getContent()), found.getPageable(), found.getTotalElements());
    }

    /**
     * Summaries (main technologies, saved state) for already loaded ideas of one user, in the
     * given order. Used by the library so the summary shape stays defined in one place.
     */
    @Transactional(readOnly = true)
    public List<IdeaSummaryView> summaries(UUID userId, List<ProjectIdea> found) {
        Map<UUID, TechnologyView> technologies = catalog.findByIds(found.stream()
                .flatMap(i -> i.getTechnologies().stream())
                .map(IdeaTechnology::technologyId)
                .distinct()
                .toList());
        Map<UUID, SavedState> saved = found.isEmpty() ? Map.of()
                : savedState.find(userId, found.stream().map(ProjectIdea::getId).toList());
        return found.stream().map(i -> summary(i, technologies, saved.get(i.getId()))).toList();
    }

    /** Idea titles of each request, best first. Requests without ideas are absent. */
    @Transactional(readOnly = true)
    public Map<UUID, List<String>> titlesByDiscoveryRequest(Collection<UUID> requestIds) {
        if (requestIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, List<String>> titles = new LinkedHashMap<>();
        for (ProjectIdeaRepository.RequestIdeaTitle row : ideas.findTitlesByDiscoveryRequestIds(requestIds)) {
            titles.computeIfAbsent(row.getRequestId(), id -> new ArrayList<>()).add(row.getTitle());
        }
        return titles;
    }

    /** Titles of the user's ideas by id; unknown ids are absent. */
    @Transactional(readOnly = true)
    public Map<UUID, String> titles(UUID userId, Collection<UUID> ideaIds) {
        Map<UUID, String> titles = new LinkedHashMap<>();
        ideas.findAllById(ideaIds).stream()
                .filter(i -> i.getUserId().equals(userId))
                .forEach(i -> titles.put(i.getId(), i.getTitle()));
        return titles;
    }

    /** Keeps the saved ideas of a request that is about to be deleted (see the repository). */
    @Transactional
    public void detachSavedIdeas(UUID userId, UUID discoveryRequestId) {
        ideas.detachSavedIdeas(userId, discoveryRequestId);
    }

    /**
     * Deletes an idea of the user. Its library entry goes with it; variants and requests derived
     * from it are kept (their link is cleared by the database).
     */
    @Transactional
    public void delete(UUID userId, UUID ideaId) {
        ProjectIdea idea = ideas.findByIdAndUserId(ideaId, userId).orElseThrow(() -> ApiException.notFound("Idea"));
        ideas.delete(idea);
    }

    /** The idea if it exists and belongs to the user. */
    @Transactional(readOnly = true)
    public Optional<IdeaDetailView> find(UUID userId, UUID ideaId) {
        return ideas.findByIdAndUserId(ideaId, userId).map(idea -> {
            Map<UUID, TechnologyView> technologies = catalog.findByIds(
                    idea.getTechnologies().stream().map(IdeaTechnology::technologyId).distinct().toList());
            List<IdeaTechnologyView> stack = idea.getTechnologies().stream()
                    .filter(t -> technologies.containsKey(t.technologyId()))
                    .sorted(Comparator.comparing(IdeaTechnology::role)
                            .thenComparing(t -> technologies.get(t.technologyId()).name()))
                    .map(t -> new IdeaTechnologyView(technologies.get(t.technologyId()), t.role(), t.reason()))
                    .toList();
            SavedState saved = savedState.find(userId, List.of(idea.getId())).get(idea.getId());
            return new IdeaDetailView(summary(idea, technologies, saved), idea.getDiscoveryRequestId(),
                    idea.getParentIdeaId(), idea.getFeatures(), stack,
                    jsonMapper.readValue(idea.getDetailsJson(), IdeaDetails.class));
        });
    }

    private static IdeaSummaryView summary(ProjectIdea idea, Map<UUID, TechnologyView> technologies,
            SavedState saved) {
        List<String> main = idea.getTechnologies().stream()
                .filter(t -> technologies.containsKey(t.technologyId()))
                .sorted(Comparator.comparing(IdeaTechnology::role))
                .map(t -> technologies.get(t.technologyId()).name())
                .distinct()
                .limit(MAIN_TECHNOLOGIES)
                .toList();
        return new IdeaSummaryView(idea.getId(), idea.getRank(), idea.getTitle(), idea.getSummary(),
                idea.getDifficulty(), idea.getDuration(), idea.getEstimatedHours(), idea.getProjectType(),
                idea.getCategory(), idea.getComplexity(), idea.getMatchExplanation(), main, idea.getCreatedAt(),
                saved);
    }

    private static IdeaDetails sanitize(IdeaDetails d) {
        UnaryOperator<String> para = s -> text(s, 4000);
        return new IdeaDetails(
                para.apply(d.problemStatement()),
                para.apply(d.targetAudience()),
                para.apply(d.realWorldUseCase()),
                text(d.architectureOverview(), 6000),
                para.apply(d.databaseRecommendations()),
                d.integrations().stream()
                        .map(i -> new IdeaDetails.Integration(line(i.name(), 80), text(i.purpose(), 500)))
                        .toList(),
                d.alternatives().stream()
                        .map(a -> new IdeaDetails.Alternative(line(a.name(), 80), line(a.replaces(), 80),
                                text(a.tradeoff(), 500)))
                        .toList(),
                items(d.difficultyRationale()),
                items(d.learningOutcomes()),
                items(d.challenges()),
                items(d.futureImprovements()));
    }

    private static List<String> items(List<String> values) {
        return values.stream().map(v -> text(v, 500)).filter(v -> !v.isEmpty()).toList();
    }

    private static String line(String value, int max) {
        String cleaned = TextSanitizer.singleLine(value, max);
        return cleaned == null ? "" : cleaned;
    }

    private static String text(String value, int max) {
        String cleaned = TextSanitizer.multiLine(value, max);
        return cleaned == null ? "" : cleaned;
    }
}
