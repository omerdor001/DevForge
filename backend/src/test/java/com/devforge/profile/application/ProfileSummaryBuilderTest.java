package com.devforge.profile.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.profile.application.ProfileViews.ProfileTechnologyView;
import com.devforge.profile.application.ProfileViews.ProfileView;
import com.devforge.profile.application.ProfileViews.TechnologyView;
import com.devforge.profile.domain.ExperienceLevel;
import com.devforge.profile.domain.Interest;
import com.devforge.profile.domain.LearningObjective;
import com.devforge.profile.domain.ProjectOrientation;
import com.devforge.profile.domain.TechnologyCategory;
import com.devforge.profile.domain.TechnologyRelation;

class ProfileSummaryBuilderTest {

    private static ProfileTechnologyView tech(String name, TechnologyRelation relation) {
        return new ProfileTechnologyView(
                new TechnologyView(UUID.randomUUID(), name, name.toLowerCase(), TechnologyCategory.LANGUAGE, true),
                relation);
    }

    @Test
    void rendersEveryPopulatedSectionInAStableOrder() {
        ProfileView profile = new ProfileView(
                ExperienceLevel.INTERMEDIATE,
                ProjectDuration.ONE_MONTH,
                EnumSet.of(Interest.DEVOPS, Interest.BACKEND),
                EnumSet.of(LearningObjective.EXPLORE_AI),
                EnumSet.of(ProjectOrientation.PORTFOLIO),
                List.of(tech("Java", TechnologyRelation.KNOWN), tech("Spring Boot", TechnologyRelation.KNOWN),
                        tech("Kafka", TechnologyRelation.PRACTICE), tech("Rust", TechnologyRelation.LEARN)),
                Instant.now());

        assertThat(ProfileSummaryBuilder.build(profile)).isEqualTo("""
                - Experience level: Intermediate
                - Uses today: Java, Spring Boot
                - Wants to practice: Kafka
                - Wants to learn: Rust
                - Interests: Backend Development, DevOps
                - Learning objectives: Explore AI development
                - Preferred project duration: 1 month
                - Prefers: Portfolio projects""");
    }

    @Test
    void omitsEmptySections() {
        ProfileView profile = new ProfileView(ExperienceLevel.BEGINNER, null, Set.of(), Set.of(), Set.of(),
                List.of(), Instant.now());

        assertThat(ProfileSummaryBuilder.build(profile)).isEqualTo("- Experience level: Beginner");
    }
}
