package com.devforge.profile.domain;

import com.devforge.common.domain.Labeled;

public enum Interest implements Labeled {
    AI_MACHINE_LEARNING("AI / Machine Learning"),
    BACKEND("Backend Development"),
    FULL_STACK("Full Stack Development"),
    DEVOPS("DevOps"),
    CYBERSECURITY("Cybersecurity"),
    AUTOMATION("Automation"),
    CLOUD_COMPUTING("Cloud Computing"),
    DISTRIBUTED_SYSTEMS("Distributed Systems"),
    DATA_ENGINEERING("Data Engineering"),
    MOBILE("Mobile Development"),
    DEVELOPER_TOOLS("Developer Tools");

    private final String label;

    Interest(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
