package com.devforge.profile.domain;

import com.devforge.common.domain.Labeled;

public enum ExperienceLevel implements Labeled {
    BEGINNER("Beginner", "Learning the fundamentals; small projects so far."),
    INTERMEDIATE("Intermediate", "Comfortable building complete applications."),
    ADVANCED("Advanced", "Designs systems and handles production concerns."),
    PROFESSIONAL("Professional", "Builds and runs software professionally.");

    private final String label;
    private final String description;

    ExperienceLevel(String label, String description) {
        this.label = label;
        this.description = description;
    }

    @Override
    public String label() {
        return label;
    }

    public String description() {
        return description;
    }
}
