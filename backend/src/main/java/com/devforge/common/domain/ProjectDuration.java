package com.devforge.common.domain;

/** How long a project is expected to take. Shared by profiles, discovery and roadmaps. */
public enum ProjectDuration implements Labeled {
    WEEKEND("Weekend project"),
    ONE_TO_TWO_WEEKS("1–2 weeks"),
    ONE_MONTH("1 month"),
    TWO_TO_THREE_MONTHS("2–3 months"),
    LONG_TERM("Long-term project");

    private final String label;

    ProjectDuration(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
