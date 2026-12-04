package com.devforge.explore.domain;

import com.devforge.common.domain.Labeled;

/**
 * Subjective comparison criteria (difficulty, duration, stack and hours are compared from the ideas' own data). Each criterion is scored 1-5 by the model against this rubric; the rubric is
 * shown to the user so the scores read as explained estimates, not facts.
 */
public enum CompareCriterion implements Labeled {
    LEARNING_VALUE("Learning value",
            "How much will building it grow this developer's skills towards their goals?",
            "Mostly repeats what the developer already knows",
            "Teaches several new, valuable skills that match their learning goals"),
    PORTFOLIO_VALUE("Portfolio value",
            "How well does it demonstrate skills to employers or clients?",
            "Common project that few reviewers would notice",
            "Distinctive, real-world project that shows depth and judgement"),
    ARCHITECTURE_COMPLEXITY("Architecture complexity",
            "How many moving parts and design decisions does the architecture involve? Higher is not better.",
            "A single deployable with straightforward layers",
            "Several cooperating components, asynchronous flows or distributed concerns"),
    IMPLEMENTATION_CHALLENGES("Implementation challenges",
            "How hard are the hardest parts to get right? Higher is not better.",
            "Well-trodden problems with plenty of examples",
            "Novel or tricky problems (concurrency, data quality, external limits) with few examples"),
    SCALABILITY_POTENTIAL("Scalability potential",
            "How far could the idea grow in users, data or features?",
            "Stays a personal or small tool",
            "Could grow into a product with many users or large data volumes"),
    SCOPE("Estimated scope",
            "How much work is the MVP relative to the stated duration? Higher means more work.",
            "Small: comfortably fits the duration",
            "Large: tight even for the stated duration");

    private final String label;
    private final String question;
    private final String scoreOne;
    private final String scoreFive;

    CompareCriterion(String label, String question, String scoreOne, String scoreFive) {
        this.label = label;
        this.question = question;
        this.scoreOne = scoreOne;
        this.scoreFive = scoreFive;
    }

    @Override
    public String label() {
        return label;
    }

    /** What the score answers. */
    public String question() {
        return question;
    }

    /** What a score of 1 means. */
    public String scoreOne() {
        return scoreOne;
    }

    /** What a score of 5 means. */
    public String scoreFive() {
        return scoreFive;
    }
}
