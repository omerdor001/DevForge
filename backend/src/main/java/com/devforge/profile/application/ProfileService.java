package com.devforge.profile.application;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.account.application.AccountService;
import com.devforge.common.text.TextSanitizer;
import com.devforge.common.web.FieldValidationException;
import com.devforge.profile.application.ProfileViews.ProfileCommand;
import com.devforge.profile.application.ProfileViews.ProfileTechnologyView;
import com.devforge.profile.application.ProfileViews.ProfileView;
import com.devforge.profile.application.ProfileViews.TechnologyInput;
import com.devforge.profile.application.ProfileViews.TechnologyView;
import com.devforge.profile.domain.DeveloperProfile;
import com.devforge.profile.domain.ProfileTechnology;
import com.devforge.profile.domain.Slugs;
import com.devforge.profile.domain.Technology;
import com.devforge.profile.domain.TechnologyRelation;
import com.devforge.profile.infra.DeveloperProfileRepository;
import com.devforge.profile.infra.TechnologyRepository;

@Service
public class ProfileService {

    public static final int MAX_TECHNOLOGY_NAME = 40;

    private final DeveloperProfileRepository profiles;
    private final TechnologyRepository technologies;
    private final AccountService accountService;
    private final TechnologyCatalogService catalog;

    public ProfileService(DeveloperProfileRepository profiles, TechnologyRepository technologies,
            AccountService accountService, TechnologyCatalogService catalog) {
        this.profiles = profiles;
        this.technologies = technologies;
        this.accountService = accountService;
        this.catalog = catalog;
    }

    @Transactional(readOnly = true)
    public Optional<ProfileView> find(UUID userId) {
        return profiles.findById(userId).map(this::toView);
    }

    /** Creates or fully replaces the profile and marks onboarding as completed. */
    @Transactional
    public ProfileView save(UUID userId, ProfileCommand command) {
        Set<ProfileTechnology> resolved = resolveTechnologies(command.technologies());
        DeveloperProfile profile = profiles.findById(userId).orElseGet(() -> new DeveloperProfile(userId));
        profile.replace(command.experienceLevel(), command.preferredDuration(),
                copy(command.interests()), copy(command.learningObjectives()), copy(command.orientations()),
                resolved);
        DeveloperProfile saved = profiles.saveAndFlush(profile);
        accountService.markOnboardingCompleted(userId);
        return toView(saved);
    }

    /** Lets a user leave onboarding without a profile; recommendations then use defaults only. */
    @Transactional
    public void skipOnboarding(UUID userId) {
        accountService.markOnboardingCompleted(userId);
    }

    private Set<ProfileTechnology> resolveTechnologies(List<TechnologyInput> inputs) {
        // Normalise and deduplicate by slug, keeping the first spelling and category given.
        Map<String, TechnologyInput> bySlug = new LinkedHashMap<>();
        Map<String, Set<TechnologyRelation>> relations = new LinkedHashMap<>();
        for (int i = 0; i < inputs.size(); i++) {
            TechnologyInput input = inputs.get(i);
            String name = TextSanitizer.singleLine(input.name(), MAX_TECHNOLOGY_NAME);
            String slug = Slugs.of(name);
            if (slug.isEmpty()) {
                throw new FieldValidationException("technologies[" + i + "].name",
                        "must contain at least one letter or digit");
            }
            bySlug.putIfAbsent(slug, new TechnologyInput(name, input.category(), input.relation()));
            relations.computeIfAbsent(slug, s -> new HashSet<>()).add(input.relation());
        }
        if (bySlug.isEmpty()) {
            return Set.of();
        }
        Map<String, TechnologyView> known = catalog.resolveOrCreate(bySlug.values().stream()
                .map(input -> new TechnologyCatalogService.NamedTechnology(input.name(), input.category()))
                .toList());

        Set<ProfileTechnology> result = new HashSet<>();
        relations.forEach((slug, rels) -> rels.forEach(
                relation -> result.add(new ProfileTechnology(known.get(slug).id(), relation))));
        return result;
    }

    private ProfileView toView(DeveloperProfile profile) {
        Set<ProfileTechnology> entries = profile.getTechnologies();
        Map<UUID, Technology> byId = technologies
                .findAllById(entries.stream().map(ProfileTechnology::technologyId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Technology::getId, Function.identity()));
        List<ProfileTechnologyView> views = entries.stream()
                .filter(e -> byId.containsKey(e.technologyId()))
                .map(e -> new ProfileTechnologyView(TechnologyView.from(byId.get(e.technologyId())), e.relation()))
                .sorted(Comparator.comparing((ProfileTechnologyView v) -> v.relation())
                        .thenComparing(v -> v.technology().category())
                        .thenComparing(v -> v.technology().name(), String.CASE_INSENSITIVE_ORDER))
                .toList();
        return new ProfileView(profile.getExperienceLevel(), profile.getPreferredDuration(),
                profile.getInterests(), profile.getLearningObjectives(), profile.getOrientations(), views,
                profile.getUpdatedAt());
    }

    private static <E extends Enum<E>> Set<E> copy(Set<E> values) {
        return values == null || values.isEmpty() ? new HashSet<>() : new HashSet<>(EnumSet.copyOf(values));
    }
}
