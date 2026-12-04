package com.devforge.profile.application;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.common.text.TextSanitizer;
import com.devforge.profile.application.ProfileViews.TechnologyView;
import com.devforge.profile.domain.Slugs;
import com.devforge.profile.domain.TechnologyCategory;
import com.devforge.profile.infra.TechnologyRepository;

/**
 * The shared technology catalog: curated search, plus name-to-entry resolution used by profiles
 * and generated ideas. Custom entries created by users are excluded from search so one user's free
 * text is never shown to another.
 */
@Service
public class TechnologyCatalogService {

    public static final int MAX_RESULTS = 50;

    private final TechnologyRepository technologies;

    public TechnologyCatalogService(TechnologyRepository technologies) {
        this.technologies = technologies;
    }

    @Transactional(readOnly = true)
    public List<TechnologyView> search(String query, TechnologyCategory category, int limit) {
        String term = TextSanitizer.singleLine(query == null ? "" : query, 40).toLowerCase(Locale.ROOT);
        String escaped = escapeLike(term);
        int size = Math.clamp(limit, 1, MAX_RESULTS);
        return technologies.searchCurated("%" + escaped + "%", escaped + "%", category, PageRequest.of(0, size))
                .stream()
                .map(TechnologyView::from)
                .toList();
    }

    /** A catalog technology by name or slug (curated or not). */
    @Transactional(readOnly = true)
    public Optional<TechnologyView> findByName(String name) {
        String slug = Slugs.of(name == null ? "" : name);
        return slug.isEmpty() ? Optional.empty() : technologies.findBySlug(slug).map(TechnologyView::from);
    }

    @Transactional(readOnly = true)
    public List<TechnologyView> allCurated() {
        return technologies.findByCuratedTrueOrderByCategoryAscNameAsc().stream()
                .map(TechnologyView::from)
                .toList();
    }

    /** A technology as named by a user or the AI, with the category to use if it is new. */
    public record NamedTechnology(String name, TechnologyCategory category) {
    }

    /**
     * Resolves names to catalog entries by slug, creating custom (non-curated) entries for unknown
     * names. Names must already be sanitised; blank slugs are skipped.
     *
     * @return entries keyed by slug ({@link Slugs#of(String)} of each input name)
     */
    @Transactional
    public Map<String, TechnologyView> resolveOrCreate(List<NamedTechnology> inputs) {
        Map<String, NamedTechnology> bySlug = new LinkedHashMap<>();
        for (NamedTechnology input : inputs) {
            String slug = Slugs.of(input.name());
            if (!slug.isEmpty()) {
                bySlug.putIfAbsent(slug, input);
            }
        }
        if (bySlug.isEmpty()) {
            return Map.of();
        }
        Map<String, TechnologyView> known = new HashMap<>();
        technologies.findBySlugIn(new ArrayList<>(bySlug.keySet()))
                .forEach(t -> known.put(t.getSlug(), TechnologyView.from(t)));
        List<String> missing = bySlug.keySet().stream().filter(slug -> !known.containsKey(slug)).toList();
        if (!missing.isEmpty()) {
            for (String slug : missing) {
                NamedTechnology input = bySlug.get(slug);
                technologies.insertCustomIfAbsent(input.name(), slug, input.category().name());
            }
            technologies.findBySlugIn(missing).forEach(t -> known.put(t.getSlug(), TechnologyView.from(t)));
        }
        return known;
    }

    @Transactional(readOnly = true)
    public Map<UUID, TechnologyView> findByIds(Collection<UUID> ids) {
        Map<UUID, TechnologyView> result = new HashMap<>();
        technologies.findAllById(ids).forEach(t -> result.put(t.getId(), TechnologyView.from(t)));
        return result;
    }

    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
