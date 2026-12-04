package com.devforge.idea.domain;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/** A technology in an idea's recommended stack (references the shared catalog). */
@Embeddable
public record IdeaTechnology(
        @Column(name = "technology_id", nullable = false) UUID technologyId,
        @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) TechRole role,
        @Column(nullable = false, length = 300) String reason) {
}
