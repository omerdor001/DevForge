package com.devforge.explore.domain;

import com.devforge.common.domain.Labeled;

/** Architecture Challenge levels, from a straightforward design to a distributed one. */
public enum ArchitectureLevel implements Labeled {
    JUNIOR("Junior"),
    MID("Mid-level"),
    SENIOR("Senior");

    private final String label;

    ArchitectureLevel(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
