package com.devforge.roadmap.domain;

import com.devforge.common.domain.Labeled;

/** How important a task is. */
public enum TaskPriority implements Labeled {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    CRITICAL("Critical");

    private final String label;

    TaskPriority(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
