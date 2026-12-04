package com.devforge.common.domain;

/** Where a saved idea is in the developer's own pipeline. Shared by the library and roadmaps. */
public enum ProjectStatus implements Labeled {
    IDEA("Idea"),
    PLANNED("Planned"),
    IN_PROGRESS("In progress"),
    COMPLETED("Completed"),
    ARCHIVED("Archived");

    private final String label;

    ProjectStatus(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
