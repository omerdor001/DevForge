package com.devforge.profile.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Catalog entry shared by all users. Curated entries are seeded by migrations; custom entries
 * ("Other") are created on demand with {@code curated = false} and are never shown to other users
 * in catalog search.
 */
@Entity
@Table(name = "technologies")
public class Technology {

    @Id
    private UUID id;

    @Column(nullable = false, length = 40)
    private String name;

    @Column(nullable = false, unique = true, length = Slugs.MAX_LENGTH)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TechnologyCategory category;

    @Column(nullable = false)
    private boolean curated;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected Technology() {
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public TechnologyCategory getCategory() {
        return category;
    }

    public boolean isCurated() {
        return curated;
    }
}
