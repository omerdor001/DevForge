package com.devforge.common.domain;

/**
 * An enum value with a human-readable label. The API exposes labels through option endpoints so
 * the frontend never hard-codes display text for server-side enums.
 */
public interface Labeled {

    String name();

    String label();
}
