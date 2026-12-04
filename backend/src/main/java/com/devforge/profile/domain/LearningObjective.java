package com.devforge.profile.domain;

import com.devforge.common.domain.Labeled;

public enum LearningObjective implements Labeled {
    LEARN_NEW_TECHNOLOGY("Learn a new technology"),
    ARCHITECTURE_AND_DESIGN("Improve architecture and system design skills"),
    PRACTICE_BACKEND_OR_FRONTEND("Practice backend or frontend development"),
    BUILD_PORTFOLIO("Build portfolio projects"),
    EXPLORE_AI("Explore AI development"),
    SOLVE_REAL_PROBLEMS("Solve real-world problems"),
    TESTING_AND_DEVOPS("Improve testing and DevOps skills");

    private final String label;

    LearningObjective(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
