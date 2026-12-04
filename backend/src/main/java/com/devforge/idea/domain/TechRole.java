package com.devforge.idea.domain;

import com.devforge.profile.domain.TechnologyCategory;

/** The part a technology plays in a project's recommended stack. */
public enum TechRole {
    LANGUAGE,
    BACKEND,
    FRONTEND,
    DATABASE,
    INFRASTRUCTURE,
    AI,
    TESTING,
    OTHER;

    /** Catalog category used when the technology has to be added to the catalog. */
    public TechnologyCategory catalogCategory() {
        return switch (this) {
            case LANGUAGE -> TechnologyCategory.LANGUAGE;
            case BACKEND, FRONTEND -> TechnologyCategory.FRAMEWORK;
            case DATABASE -> TechnologyCategory.DATABASE;
            default -> TechnologyCategory.TOOL;
        };
    }
}
