package com.devforge.profile.infra;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.devforge.profile.domain.Technology;
import com.devforge.profile.domain.TechnologyCategory;

public interface TechnologyRepository extends JpaRepository<Technology, UUID> {

    Optional<Technology> findBySlug(String slug);

    List<Technology> findBySlugIn(List<String> slugs);

    List<Technology> findByCuratedTrueOrderByCategoryAscNameAsc();

    /** Curated catalog search. {@code pattern} must already be a LIKE pattern with escaped input. */
    @Query("""
            select t from Technology t
            where t.curated = true
              and (:category is null or t.category = :category)
              and lower(t.name) like :pattern escape '\\'
            order by case when lower(t.name) like :prefix escape '\\' then 0 else 1 end, t.name""")
    List<Technology> searchCurated(@Param("pattern") String pattern, @Param("prefix") String prefix,
            @Param("category") TechnologyCategory category, Pageable pageable);

    /**
     * Inserts a custom (non-curated) technology unless one with the slug exists. Safe under
     * concurrent requests: the unique slug index arbitrates and the loser is a no-op.
     */
    @Modifying
    @Query(value = """
            insert into technologies (id, name, slug, category, curated)
            values (gen_random_uuid(), :name, :slug, :category, false)
            on conflict (slug) do nothing""", nativeQuery = true)
    void insertCustomIfAbsent(@Param("name") String name, @Param("slug") String slug,
            @Param("category") String category);
}
