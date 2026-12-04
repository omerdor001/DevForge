package com.devforge.ai.provider;

/** Capability/cost tier; mapped to concrete model names by each provider's configuration. */
public enum ModelTier {
    /** Cheap and fast: summaries, classification. */
    FAST,
    /** Default for generation: ideas, roadmaps, comparisons. */
    STANDARD
}
