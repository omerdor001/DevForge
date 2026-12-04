package com.devforge.profile.domain;

import com.devforge.common.domain.Labeled;

/** How a developer relates to a technology. A technology may appear under several relations. */
public enum TechnologyRelation implements Labeled {
    KNOWN("I already use it"),
    PRACTICE("I want to practice it"),
    LEARN("I want to learn it");

    private final String label;

    TechnologyRelation(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
