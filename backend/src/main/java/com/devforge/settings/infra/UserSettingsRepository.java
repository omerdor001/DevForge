package com.devforge.settings.infra;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.devforge.settings.domain.UserSettings;

public interface UserSettingsRepository extends JpaRepository<UserSettings, UUID> {
}
