package com.devforge.explore.domain;

import com.devforge.common.domain.Labeled;

/** Overall complexity of an architecture level. */
public enum ComplexityRating implements Labeled {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High");

    private final String label;

    ComplexityRating(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
