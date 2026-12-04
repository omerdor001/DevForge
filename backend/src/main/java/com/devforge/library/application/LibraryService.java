package com.devforge.library.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.common.domain.ProjectStatus;
import com.devforge.common.text.TextSanitizer;
import com.devforge.common.web.ApiException;
import com.devforge.common.web.ErrorCode;
import com.devforge.idea.application.IdeaService;
import com.devforge.idea.application.IdeaViews.IdeaSummaryView;
import com.devforge.idea.domain.ProjectIdea;
import com.devforge.idea.infra.ProjectIdeaRepository;
import com.devforge.library.application.LibraryViews.LibraryQuery;
import com.devforge.library.application.LibraryViews.SavedProjectUpdate;
import com.devforge.library.application.LibraryViews.SavedProjectView;
import com.devforge.library.application.RoadmapProgressLookup.RoadmapProgress;
import com.devforge.library.domain.SavedProject;
import com.devforge.library.infra.SavedProjectRepository;
import com.devforge.profile.application.ProfileViews.TechnologyView;
import com.devforge.profile.application.TechnologyCatalogService;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

/** The user's library: saving ideas and organising them with status, favorite and notes. */
@Service
public class LibraryService {

    public static final int MAX_NOTES = 10_000;
    static final int MAX_TEXT_QUERY = 100;
    private static final char LIKE_ESCAPE = '\\';

    private final SavedProjectRepository savedProjects;
    private final ProjectIdeaRepository ideas;
    private final IdeaService ideaService;
    private final TechnologyCatalogService catalog;
    private final RoadmapProgressLookup roadmapProgress;
    private final Clock clock;

    public LibraryService(SavedProjectRepository savedProjects, ProjectIdeaRepository ideas, IdeaService ideaService,
            TechnologyCatalogService catalog, RoadmapProgressLookup roadmapProgress, Clock clock) {
        this.savedProjects = savedProjects;
        this.ideas = ideas;
        this.ideaService = ideaService;
        this.catalog = catalog;
        this.roadmapProgress = roadmapProgress;
        this.clock = clock;
    }

    /** Saves an idea of the user; saving an already saved idea returns the existing entry unchanged. */
    @Transactional
    public SavedProjectView save(UUID userId, UUID ideaId) {
        requireOwnedIdea(userId, ideaId);
        savedProjects.insertIfAbsent(UUID.randomUUID(), userId, ideaId);
        return get(userId, ideaId);
    }

    /**
     * Called when the idea's first roadmap is ready: saves the idea if needed and moves it from
     * IDEA to PLANNED. Projects already further along keep their status.
     */
    @Transactional
    public void markPlanned(UUID userId, UUID ideaId) {
        savedProjects.insertIfAbsent(UUID.randomUUID(), userId, ideaId);
        SavedProject saved = find(userId, ideaId);
        if (saved.getStatus() == ProjectStatus.IDEA) {
            saved.changeStatus(ProjectStatus.PLANNED, clock.instant());
            saved.touch(clock.instant());
        }
    }

    /** Removes the idea from the library (idempotent). The idea itself is kept. */
    @Transactional
    public void unsave(UUID userId, UUID ideaId) {
        requireOwnedIdea(userId, ideaId);
        savedProjects.deleteByUserIdAndIdeaId(userId, ideaId);
    }

    @Transactional(readOnly = true)
    public SavedProjectView get(UUID userId, UUID ideaId) {
        return toViews(userId, List.of(find(userId, ideaId))).getFirst();
    }

    /**
     * Applies a partial update. The caller's {@code version} must match the stored one, so an edit
     * made from a stale screen is rejected with {@code CONFLICT_VERSION} instead of overwriting.
     */
    @Transactional
    public SavedProjectView update(UUID userId, UUID ideaId, SavedProjectUpdate update) {
        SavedProject saved = find(userId, ideaId);
        if (saved.getVersion() != update.version()) {
            throw new ApiException(ErrorCode.CONFLICT_VERSION,
                    "This project was changed elsewhere. Reload and try again.");
        }
        if (update.status() != null) {
            saved.changeStatus(update.status(), clock.instant());
        }
        if (update.favorite() != null) {
            saved.setFavorite(update.favorite());
        }
        if (update.notes() != null) {
            String notes = TextSanitizer.multiLine(update.notes(), MAX_NOTES);
            saved.setNotes(notes == null || notes.isBlank() ? null : notes);
        }
        saved.touch(clock.instant());
        savedProjects.saveAndFlush(saved);
        return toViews(userId, List.of(saved)).getFirst();
    }

    @Transactional(readOnly = true)
    public Page<SavedProjectView> list(UUID userId, LibraryQuery query) {
        Sort sort = switch (query.sort()) {
            case CREATED -> Sort.by(Sort.Order.desc("createdAt"));
            case TITLE -> Sort.by(Sort.Order.asc("idea.title"));
            case UPDATED -> Sort.by(Sort.Order.desc("updatedAt"));
        };
        PageRequest pageable = PageRequest.of(query.page(), query.size(), sort.and(Sort.by("id")));

        UUID technologyId = null;
        if (query.technology() != null && !query.technology().isBlank()) {
            Optional<UUID> found = catalog.findByName(query.technology()).map(TechnologyView::id);
            if (found.isEmpty()) {
                return Page.empty(pageable);
            }
            technologyId = found.get();
        }
        Page<SavedProject> found = savedProjects.findAll(specification(userId, query, technologyId), pageable);
        return new PageImpl<>(toViews(userId, found.getContent()), pageable, found.getTotalElements());
    }

    private static Specification<SavedProject> specification(UUID userId, LibraryQuery query,
            @Nullable UUID technologyId) {
        String text = TextSanitizer.singleLine(query.text(), MAX_TEXT_QUERY);
        return (root, cq, cb) -> {
            Join<SavedProject, ProjectIdea> idea = root.join("idea");
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("userId"), userId));
            if (!query.statuses().isEmpty()) {
                predicates.add(root.get("status").in(query.statuses()));
            }
            if (query.favorite() != null) {
                predicates.add(cb.equal(root.get("favorite"), query.favorite()));
            }
            if (query.difficulty() != null) {
                predicates.add(cb.equal(idea.get("difficulty"), query.difficulty()));
            }
            if (technologyId != null) {
                Subquery<UUID> withTechnology = cq.subquery(UUID.class);
                Root<ProjectIdea> candidate = withTechnology.from(ProjectIdea.class);
                Join<ProjectIdea, Object> technology = candidate.join("technologies");
                withTechnology.select(candidate.get("id")).where(
                        cb.equal(candidate.get("id"), idea.get("id")),
                        cb.equal(technology.get("technologyId"), technologyId));
                predicates.add(cb.exists(withTechnology));
            }
            if (text != null && !text.isBlank()) {
                String pattern = "%" + escapeLike(text.toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(idea.get("title")), pattern, LIKE_ESCAPE),
                        cb.like(cb.lower(idea.get("summary")), pattern, LIKE_ESCAPE)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private List<SavedProjectView> toViews(UUID userId, List<SavedProject> found) {
        List<IdeaSummaryView> summaries = ideaService.summaries(userId,
                found.stream().map(SavedProject::getIdea).toList());
        Map<UUID, RoadmapProgress> progress = found.isEmpty() ? Map.of()
                : roadmapProgress.find(userId, found.stream().map(SavedProject::getIdeaId).toList());
        List<SavedProjectView> views = new ArrayList<>(found.size());
        for (int i = 0; i < found.size(); i++) {
            SavedProject s = found.get(i);
            views.add(new SavedProjectView(s.getIdeaId(), s.getStatus(), s.isFavorite(), s.getNotes(),
                    s.getVersion(), s.getCreatedAt(), s.getUpdatedAt(), s.getStatusChangedAt(), summaries.get(i),
                    progress.get(s.getIdeaId())));
        }
        return views;
    }

    private SavedProject find(UUID userId, UUID ideaId) {
        return savedProjects.findByUserIdAndIdeaId(userId, ideaId)
                .orElseThrow(() -> ApiException.notFound("Saved project"));
    }

    private void requireOwnedIdea(UUID userId, UUID ideaId) {
        if (!ideas.existsByIdAndUserId(ideaId, userId)) {
            throw ApiException.notFound("Idea");
        }
    }

    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
