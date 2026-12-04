package com.devforge.profile.infra;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.devforge.profile.domain.DeveloperProfile;

public interface DeveloperProfileRepository extends JpaRepository<DeveloperProfile, UUID> {
}
