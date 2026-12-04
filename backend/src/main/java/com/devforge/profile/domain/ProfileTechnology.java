package com.devforge.profile.domain;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/** A technology in a developer profile, with how the developer relates to it. */
@Embeddable
public record ProfileTechnology(
        @Column(name = "technology_id", nullable = false) UUID technologyId,
        @Enumerated(EnumType.STRING) @Column(nullable = false, length = 10) TechnologyRelation relation) {
}
