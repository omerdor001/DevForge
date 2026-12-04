package com.devforge.profile.domain;

import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.devforge.common.domain.ProjectDuration;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** One profile per user (shared primary key with {@code users}). */
@Entity
@Table(name = "developer_profiles")
public class DeveloperProfile {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "experience_level", nullable = false, length = 20)
    private ExperienceLevel experienceLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "preferred_duration", length = 30)
    private ProjectDuration preferredDuration;

    @ElementCollection
    @CollectionTable(name = "profile_interests", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "interest", nullable = false, length = 40)
    private Set<Interest> interests = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "profile_learning_objectives", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "objective", nullable = false, length = 40)
    private Set<LearningObjective> learningObjectives = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "profile_orientations", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "orientation", nullable = false, length = 20)
    private Set<ProjectOrientation> orientations = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "profile_technologies", joinColumns = @JoinColumn(name = "user_id"))
    private Set<ProfileTechnology> technologies = new HashSet<>();

    @Version
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DeveloperProfile() {
    }

    public DeveloperProfile(UUID userId) {
        this.userId = userId;
    }

    /** Replaces the whole profile (PUT semantics). Collections are updated in place for Hibernate. */
    public void replace(ExperienceLevel experienceLevel, ProjectDuration preferredDuration, Set<Interest> interests,
            Set<LearningObjective> learningObjectives, Set<ProjectOrientation> orientations,
            Set<ProfileTechnology> technologies) {
        this.experienceLevel = experienceLevel;
        this.preferredDuration = preferredDuration;
        replaceAll(this.interests, interests);
        replaceAll(this.learningObjectives, learningObjectives);
        replaceAll(this.orientations, orientations);
        replaceAll(this.technologies, technologies);
    }

    private static <T> void replaceAll(Set<T> target, Set<T> source) {
        target.retainAll(source);
        target.addAll(source);
    }

    public UUID getUserId() {
        return userId;
    }

    public ExperienceLevel getExperienceLevel() {
        return experienceLevel;
    }

    public ProjectDuration getPreferredDuration() {
        return preferredDuration;
    }

    public Set<Interest> getInterests() {
        return interests.isEmpty() ? EnumSet.noneOf(Interest.class) : EnumSet.copyOf(interests);
    }

    public Set<LearningObjective> getLearningObjectives() {
        return learningObjectives.isEmpty()
                ? EnumSet.noneOf(LearningObjective.class)
                : EnumSet.copyOf(learningObjectives);
    }

    public Set<ProjectOrientation> getOrientations() {
        return orientations.isEmpty() ? EnumSet.noneOf(ProjectOrientation.class) : EnumSet.copyOf(orientations);
    }

    public Set<ProfileTechnology> getTechnologies() {
        return Set.copyOf(technologies);
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
