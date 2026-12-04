package com.devforge.idea.domain;

import com.devforge.common.domain.Labeled;

/** Engineering difficulty of a project idea (see PLAN.md and INIT_PROMPT section 7). */
public enum Difficulty implements Labeled {
    BEGINNER("Beginner"),
    INTERMEDIATE("Intermediate"),
    ADVANCED("Advanced"),
    EXPERT("Expert");

    private final String label;

    Difficulty(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
