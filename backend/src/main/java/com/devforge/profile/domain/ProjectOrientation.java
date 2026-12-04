package com.devforge.profile.domain;

import com.devforge.common.domain.Labeled;

/** What kind of outcome the developer wants from a project. */
public enum ProjectOrientation implements Labeled {
    PERSONAL_USE("Products I'll use myself"),
    PORTFOLIO("Portfolio projects"),
    COMMERCIAL("Commercial product ideas");

    private final String label;

    ProjectOrientation(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
