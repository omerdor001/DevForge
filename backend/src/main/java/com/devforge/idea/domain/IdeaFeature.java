package com.devforge.idea.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record IdeaFeature(
        @Column(nullable = false, length = 120) String title,
        @Column(nullable = false, length = 1000) String description,
        @Column(name = "is_mvp", nullable = false) boolean mvp) {
}
