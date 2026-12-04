package com.devforge.idea.domain;

import com.devforge.common.domain.Labeled;

public enum Complexity implements Labeled {
    SMALL("Small application"),
    MEDIUM("Medium-sized application"),
    LARGE("Large-scale system");

    private final String label;

    Complexity(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
