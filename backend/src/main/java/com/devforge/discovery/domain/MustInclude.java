package com.devforge.discovery.domain;

import com.devforge.common.domain.Labeled;

public enum MustInclude implements Labeled {
    AI_CAPABILITIES("AI capabilities"),
    EXTERNAL_APIS("External API integrations"),
    AUTHENTICATION("Authentication and authorization"),
    DEPLOYMENT("Deployment and cloud infrastructure"),
    TESTING_CICD("Testing and CI/CD");

    private final String label;

    MustInclude(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
