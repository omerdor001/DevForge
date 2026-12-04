package com.devforge.idea.domain;

import com.devforge.common.domain.Labeled;

public enum ProjectType implements Labeled {
    REAL_WORLD_PRODUCT("Real-world product"),
    SAAS("SaaS application"),
    DEVELOPER_TOOL("Developer tool"),
    AUTOMATION_TOOL("Automation tool"),
    AI_APPLICATION("AI-powered application"),
    ENTERPRISE_SYSTEM("Enterprise system"),
    DISTRIBUTED_SYSTEM("Distributed system"),
    OPEN_SOURCE("Open-source project"),
    PERSONAL_PRODUCTIVITY("Personal productivity tool");

    private final String label;

    ProjectType(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
