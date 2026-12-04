package com.devforge.roadmap.domain;

import com.devforge.common.domain.Labeled;

/** The five roadmap phases, in delivery order (the ordinal is the display position). */
public enum RoadmapPhaseType implements Labeled {
    PLANNING("Planning"),
    DESIGN("Design"),
    DEVELOPMENT("Development"),
    TESTING("Testing"),
    DEPLOYMENT("Deployment");

    private final String label;

    RoadmapPhaseType(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
