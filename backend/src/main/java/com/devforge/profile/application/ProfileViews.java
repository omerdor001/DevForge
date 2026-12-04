package com.devforge.profile.application;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.profile.domain.ExperienceLevel;
import com.devforge.profile.domain.Interest;
import com.devforge.profile.domain.LearningObjective;
import com.devforge.profile.domain.ProjectOrientation;
import com.devforge.profile.domain.Technology;
import com.devforge.profile.domain.TechnologyCategory;
import com.devforge.profile.domain.TechnologyRelation;

/** Read models and commands exposed by the profile module to its controllers and other modules. */
public final class ProfileViews {

    private ProfileViews() {
    }

    public record TechnologyView(UUID id, String name, String slug, TechnologyCategory category, boolean curated) {

        static TechnologyView from(Technology technology) {
            return new TechnologyView(technology.getId(), technology.getName(), technology.getSlug(),
                    technology.getCategory(), technology.isCurated());
        }
    }

    public record ProfileTechnologyView(TechnologyView technology, TechnologyRelation relation) {
    }

    public record ProfileView(
            ExperienceLevel experienceLevel,
            ProjectDuration preferredDuration,
            Set<Interest> interests,
            Set<LearningObjective> learningObjectives,
            Set<ProjectOrientation> orientations,
            List<ProfileTechnologyView> technologies,
            Instant updatedAt) {

        public List<String> technologyNames(TechnologyRelation relation) {
            return technologies.stream()
                    .filter(t -> t.relation() == relation)
                    .map(t -> t.technology().name())
                    .toList();
        }
    }

    public record TechnologyInput(String name, TechnologyCategory category, TechnologyRelation relation) {
    }

    public record ProfileCommand(
            ExperienceLevel experienceLevel,
            ProjectDuration preferredDuration,
            Set<Interest> interests,
            Set<LearningObjective> learningObjectives,
            Set<ProjectOrientation> orientations,
            List<TechnologyInput> technologies) {
    }
}
