package com.devforge.profile.api;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.devforge.common.domain.Labeled;
import com.devforge.common.domain.ProjectDuration;
import com.devforge.profile.application.ProfileViews.ProfileCommand;
import com.devforge.profile.application.ProfileViews.ProfileView;
import com.devforge.profile.application.ProfileViews.TechnologyInput;
import com.devforge.profile.application.ProfileViews.TechnologyView;
import com.devforge.profile.domain.ExperienceLevel;
import com.devforge.profile.domain.Interest;
import com.devforge.profile.domain.LearningObjective;
import com.devforge.profile.domain.ProjectOrientation;
import com.devforge.profile.domain.TechnologyCategory;
import com.devforge.profile.domain.TechnologyRelation;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ProfileDtos {

    private ProfileDtos() {
    }

    public record TechnologyEntry(
            @NotBlank @Size(max = 40) String name,
            @NotNull TechnologyCategory category,
            @NotNull TechnologyRelation relation) {
    }

    @Schema(description = "Full replacement of the developer profile. Empty collections are allowed.")
    public record ProfileRequest(
            @NotNull ExperienceLevel experienceLevel,
            ProjectDuration preferredDuration,
            @NotNull Set<@NotNull Interest> interests,
            @NotNull Set<@NotNull LearningObjective> learningObjectives,
            @NotNull Set<@NotNull ProjectOrientation> orientations,
            @NotNull @Size(max = 60) List<@NotNull @Valid TechnologyEntry> technologies) {

        ProfileCommand toCommand() {
            return new ProfileCommand(experienceLevel, preferredDuration, interests, learningObjectives,
                    orientations, technologies.stream()
                            .map(t -> new TechnologyInput(t.name(), t.category(), t.relation()))
                            .toList());
        }
    }

    public record TechnologyResponse(UUID id, String name, String slug, TechnologyCategory category,
            boolean curated) {

        static TechnologyResponse from(TechnologyView view) {
            return new TechnologyResponse(view.id(), view.name(), view.slug(), view.category(), view.curated());
        }
    }

    public record ProfileTechnologyResponse(TechnologyResponse technology, TechnologyRelation relation) {
    }

    public record ProfileResponse(
            ExperienceLevel experienceLevel,
            @Schema(nullable = true) ProjectDuration preferredDuration,
            Set<Interest> interests,
            Set<LearningObjective> learningObjectives,
            Set<ProjectOrientation> orientations,
            List<ProfileTechnologyResponse> technologies,
            Instant updatedAt) {

        static ProfileResponse from(ProfileView view) {
            return new ProfileResponse(view.experienceLevel(), view.preferredDuration(), view.interests(),
                    view.learningObjectives(), view.orientations(),
                    view.technologies().stream()
                            .map(t -> new ProfileTechnologyResponse(TechnologyResponse.from(t.technology()),
                                    t.relation()))
                            .toList(),
                    view.updatedAt());
        }
    }

    public record OptionResponse(String value, String label, @Schema(nullable = true) String description) {

        public static <E extends Enum<E> & Labeled> List<OptionResponse> of(Class<E> type) {
            return Arrays.stream(type.getEnumConstants())
                    .map(e -> new OptionResponse(e.name(), e.label(),
                            e instanceof ExperienceLevel level ? level.description() : null))
                    .toList();
        }
    }

    public record ProfileOptionsResponse(
            List<OptionResponse> experienceLevels,
            List<OptionResponse> interests,
            List<OptionResponse> learningObjectives,
            List<OptionResponse> durations,
            List<OptionResponse> orientations,
            List<OptionResponse> technologyCategories,
            List<OptionResponse> technologyRelations,
            @Schema(description = "The curated catalog, ordered by category then name.")
            List<TechnologyResponse> suggestedTechnologies) {
    }
}
