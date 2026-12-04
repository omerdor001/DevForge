package com.devforge.profile.domain;

import com.devforge.common.domain.Labeled;

public enum TechnologyCategory implements Labeled {
    LANGUAGE("Programming languages"),
    FRAMEWORK("Frameworks"),
    DATABASE("Databases"),
    TOOL("Tools & platforms");

    private final String label;

    TechnologyCategory(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
