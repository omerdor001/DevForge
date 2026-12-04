package com.devforge.profile.api;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.devforge.common.domain.ProjectDuration;
import com.devforge.common.security.AuthenticatedUser;
import com.devforge.common.web.ApiException;
import com.devforge.profile.api.ProfileDtos.OptionResponse;
import com.devforge.profile.api.ProfileDtos.ProfileOptionsResponse;
import com.devforge.profile.api.ProfileDtos.ProfileRequest;
import com.devforge.profile.api.ProfileDtos.ProfileResponse;
import com.devforge.profile.api.ProfileDtos.TechnologyResponse;
import com.devforge.profile.application.ProfileService;
import com.devforge.profile.application.TechnologyCatalogService;
import com.devforge.profile.domain.ExperienceLevel;
import com.devforge.profile.domain.Interest;
import com.devforge.profile.domain.LearningObjective;
import com.devforge.profile.domain.ProjectOrientation;
import com.devforge.profile.domain.TechnologyCategory;
import com.devforge.profile.domain.TechnologyRelation;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@Tag(name = "Profile")
public class ProfileController {

    private final ProfileService profileService;
    private final TechnologyCatalogService catalogService;

    public ProfileController(ProfileService profileService, TechnologyCatalogService catalogService) {
        this.profileService = profileService;
        this.catalogService = catalogService;
    }

    @GetMapping("/api/v1/profile")
    @Operation(summary = "The current user's developer profile", description = "404 NOT_FOUND until the "
            + "profile has been created.")
    public ProfileResponse get(@AuthenticationPrincipal AuthenticatedUser user) {
        return profileService.find(user.id())
                .map(ProfileResponse::from)
                .orElseThrow(() -> ApiException.notFound("Profile"));
    }

    @PutMapping("/api/v1/profile")
    @Operation(summary = "Create or replace the developer profile", description = "Also completes onboarding. "
            + "Unknown technology names are added as custom entries (\"Other\").")
    public ProfileResponse put(@AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ProfileRequest body) {
        return ProfileResponse.from(profileService.save(user.id(), body.toCommand()));
    }

    @PostMapping("/api/v1/profile/skip-onboarding")
    @Operation(summary = "Finish onboarding without creating a profile")
    public ResponseEntity<Void> skipOnboarding(@AuthenticationPrincipal AuthenticatedUser user) {
        profileService.skipOnboarding(user.id());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/profile/options")
    @Operation(summary = "Selectable values and labels for profile fields, plus the curated catalog")
    public ProfileOptionsResponse options() {
        return new ProfileOptionsResponse(
                OptionResponse.of(ExperienceLevel.class),
                OptionResponse.of(Interest.class),
                OptionResponse.of(LearningObjective.class),
                OptionResponse.of(ProjectDuration.class),
                OptionResponse.of(ProjectOrientation.class),
                OptionResponse.of(TechnologyCategory.class),
                OptionResponse.of(TechnologyRelation.class),
                catalogService.allCurated().stream().map(TechnologyResponse::from).toList());
    }

    @GetMapping("/api/v1/technologies")
    @Operation(summary = "Search the curated technology catalog")
    public List<TechnologyResponse> searchTechnologies(
            @RequestParam(defaultValue = "") String query,
            @RequestParam(required = false) TechnologyCategory category,
            @RequestParam(defaultValue = "20") int limit) {
        return catalogService.search(query, category, limit).stream().map(TechnologyResponse::from).toList();
    }
}
