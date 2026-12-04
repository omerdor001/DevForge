package com.devforge.explore.domain;

import com.devforge.common.domain.Labeled;

/** The exploration tools. */
public enum ExplorationKind implements Labeled {
    COMPARISON("Comparison"),
    ARCHITECTURE_CHALLENGE("Architecture challenge"),
    STACK_EXPERIMENT("Stack experiment");

    private final String label;

    ExplorationKind(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
