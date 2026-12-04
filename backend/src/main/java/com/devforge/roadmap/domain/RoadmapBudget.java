package com.devforge.roadmap.domain;

import com.devforge.common.domain.ProjectDuration;

/**
 * Converts a timeframe and weekly availability into an effort budget. MVP tasks must fit within
 * {@link #MVP_TOLERANCE} times the budget; optional tasks may go beyond it.
 */
public final class RoadmapBudget {

    public static final int DEFAULT_HOURS_PER_WEEK = 10;
    public static final int MIN_HOURS_PER_WEEK = 1;
    public static final int MAX_HOURS_PER_WEEK = 80;
    /** A weekend project is about two full days, whatever the weekly availability. */
    static final int WEEKEND_HOURS = 16;
    public static final double MVP_TOLERANCE = 1.3;

    private RoadmapBudget() {
    }

    public static int weeks(ProjectDuration timeframe) {
        return switch (timeframe) {
            case WEEKEND -> 0;
            case ONE_TO_TWO_WEEKS -> 2;
            case ONE_MONTH -> 4;
            case TWO_TO_THREE_MONTHS -> 12;
            case LONG_TERM -> 24;
        };
    }

    public static int hours(ProjectDuration timeframe, int hoursPerWeek) {
        return timeframe == ProjectDuration.WEEKEND ? WEEKEND_HOURS : weeks(timeframe) * hoursPerWeek;
    }

    public static int maxMvpHours(int budgetHours) {
        return (int) Math.floor(budgetHours * MVP_TOLERANCE);
    }
}
