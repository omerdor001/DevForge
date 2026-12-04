package com.devforge.discovery.domain;

import com.devforge.common.domain.Labeled;

public enum TechnologyPreference implements Labeled {
    EXISTING_STACK("Use my existing stack"),
    LEARN_NEW("Learn a new technology"),
    MIX("Mix familiar and unfamiliar technologies"),
    AI_CHOOSES("Let AI choose the optimal stack");

    private final String label;

    TechnologyPreference(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
