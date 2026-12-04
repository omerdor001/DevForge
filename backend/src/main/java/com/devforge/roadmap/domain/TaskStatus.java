package com.devforge.roadmap.domain;

import com.devforge.common.domain.Labeled;

/** Completion status of a task. SKIPPED tasks do not count towards progress. */
public enum TaskStatus implements Labeled {
    TODO("To do"),
    IN_PROGRESS("In progress"),
    DONE("Done"),
    SKIPPED("Skipped");

    private final String label;

    TaskStatus(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
