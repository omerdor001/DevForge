package com.devforge.settings.application;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.settings.domain.UserSettings;
import com.devforge.settings.domain.UserSettings.DiscoveryMode;
import com.devforge.settings.domain.UserSettings.Theme;
import com.devforge.settings.infra.UserSettingsRepository;

@Service
public class SettingsService {

    private final UserSettingsRepository repository;

    public SettingsService(UserSettingsRepository repository) {
        this.repository = repository;
    }

    public record SettingsView(Theme theme, DiscoveryMode defaultDiscoveryMode) {

        static SettingsView from(UserSettings settings) {
            return new SettingsView(settings.getTheme(), settings.getDefaultDiscoveryMode());
        }
    }

    @Transactional
    public void createDefaults(UUID userId) {
        repository.save(new UserSettings(userId));
    }

    @Transactional
    public SettingsView get(UUID userId) {
        return SettingsView.from(findOrCreate(userId));
    }

    @Transactional
    public SettingsView update(UUID userId, Theme theme, DiscoveryMode defaultDiscoveryMode) {
        UserSettings settings = findOrCreate(userId);
        settings.update(theme, defaultDiscoveryMode);
        return SettingsView.from(repository.saveAndFlush(settings));
    }

    private UserSettings findOrCreate(UUID userId) {
        return repository.findById(userId).orElseGet(() -> repository.save(new UserSettings(userId)));
    }
}
