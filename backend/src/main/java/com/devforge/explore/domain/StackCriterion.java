package com.devforge.explore.domain;

import com.devforge.common.domain.Labeled;

/**
 * Criteria for comparing technology stacks for the same project. Each criterion is scored 1-5 by the model against this rubric; the rubric is
 * shown to the user so the scores read as explained estimates, not facts.
 */
public enum StackCriterion implements Labeled {
    DEVELOPMENT_COMPLEXITY("Development complexity",
            "How much effort and ceremony does building this project take with the stack? Higher is not better.",
            "Little boilerplate; quick to build for this project",
            "Much setup, configuration or boilerplate for this project"),
    LEARNING_VALUE("Learning value",
            "How much would this developer learn, given their current skills and goals?",
            "Little new for this developer",
            "Substantial, goal-relevant learning"),
    ECOSYSTEM("Ecosystem and tooling",
            "How mature are the libraries, tools and community for what this project needs?",
            "Gaps the developer would have to fill themselves",
            "Mature libraries and tools for every part of the project"),
    PERFORMANCE("Performance considerations",
            "How well does the stack meet this project's performance needs?",
            "Likely to struggle with the project's performance needs",
            "Comfortably exceeds the project's performance needs"),
    SCALABILITY("Scalability considerations",
            "How easily could the project scale with this stack?",
            "Scaling would need significant rework",
            "Scales with standard, well-documented approaches"),
    DEPLOYMENT("Deployment considerations",
            "How simple is it to build, ship and operate?",
            "Complex builds, runtimes or hosting needs",
            "Simple to containerize, host and operate"),
    PROJECT_FIT("Suitability for the project",
            "How well does the stack fit this project's specific requirements?",
            "Poor fit for key requirements",
            "Excellent fit for the key requirements");

    private final String label;
    private final String question;
    private final String scoreOne;
    private final String scoreFive;

    StackCriterion(String label, String question, String scoreOne, String scoreFive) {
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
