package com.devforge.roadmap.domain;

import com.devforge.common.domain.Labeled;

/** Whether a task is part of the minimum viable product or an optional enhancement. */
public enum TaskScope implements Labeled {
    MVP("MVP"),
    OPTIONAL("Optional");

    private final String label;

    TaskScope(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
