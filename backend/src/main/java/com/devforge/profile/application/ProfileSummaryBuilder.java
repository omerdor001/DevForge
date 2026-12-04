package com.devforge.profile.application;

import java.util.Collection;
import java.util.Comparator;
import java.util.stream.Collectors;

import com.devforge.common.domain.Labeled;
import com.devforge.profile.application.ProfileViews.ProfileView;
import com.devforge.profile.domain.TechnologyRelation;

/**
 * Renders a developer profile as the compact, deterministic text block that AI prompts embed
 * (Milestone 3+). Lines with no data are omitted so prompts stay short.
 */
public final class ProfileSummaryBuilder {

    private ProfileSummaryBuilder() {
    }

    public static String build(ProfileView profile) {
        StringBuilder out = new StringBuilder();
        line(out, "Experience level", profile.experienceLevel() == null ? null : profile.experienceLevel().label());
        line(out, "Uses today", String.join(", ", profile.technologyNames(TechnologyRelation.KNOWN)));
        line(out, "Wants to practice", String.join(", ", profile.technologyNames(TechnologyRelation.PRACTICE)));
        line(out, "Wants to learn", String.join(", ", profile.technologyNames(TechnologyRelation.LEARN)));
        line(out, "Interests", labels(profile.interests()));
        line(out, "Learning objectives", labels(profile.learningObjectives()));
        line(out, "Preferred project duration",
                profile.preferredDuration() == null ? null : profile.preferredDuration().label());
        line(out, "Prefers", labels(profile.orientations()));
        return out.toString().stripTrailing();
    }

    /** Labels in enum declaration order, so the output is deterministic. */
    private static <E extends Enum<E> & Labeled> String labels(Collection<E> values) {
        return values.stream()
                .sorted(Comparator.comparingInt(Enum::ordinal))
                .map(Labeled::label)
                .collect(Collectors.joining(", "));
    }

    private static void line(StringBuilder out, String label, String value) {
        if (value != null && !value.isBlank()) {
            out.append("- ").append(label).append(": ").append(value).append('\n');
        }
    }
}
