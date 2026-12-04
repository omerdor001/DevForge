package com.devforge.discovery.domain;

public enum DiscoveryMode {
    /** Natural-language search (Mode A). */
    SEARCH,
    /** Guided generator wizard (Mode B). */
    GENERATE,
    /** "Surprise me": no input besides the profile. */
    SURPRISE,
    /** Alternative versions of an existing idea ({@code parentIdeaId}); the query holds the optional instruction. */
    VARIANT
}
