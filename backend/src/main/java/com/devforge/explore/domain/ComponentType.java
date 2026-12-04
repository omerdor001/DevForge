package com.devforge.explore.domain;

import com.devforge.common.domain.Labeled;

/** Kinds of architecture diagram nodes; the frontend lays nodes out in columns by type. */
public enum ComponentType implements Labeled {
    CLIENT("Client"),
    GATEWAY("Gateway"),
    SERVICE("Service"),
    WORKER("Worker"),
    CACHE("Cache"),
    QUEUE("Queue"),
    DATABASE("Database"),
    STORAGE("Storage"),
    EXTERNAL("External service");

    private final String label;

    ComponentType(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
