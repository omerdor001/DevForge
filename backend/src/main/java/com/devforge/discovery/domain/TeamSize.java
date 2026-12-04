package com.devforge.discovery.domain;

import com.devforge.common.domain.Labeled;

public enum TeamSize implements Labeled {
    SOLO("Solo"),
    TEAM("Team");

    private final String label;

    TeamSize(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
