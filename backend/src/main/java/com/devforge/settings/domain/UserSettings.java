package com.devforge.settings.domain;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "user_settings")
public class UserSettings {

    public enum Theme { LIGHT, DARK, SYSTEM }

    public enum DiscoveryMode { SEARCH, GENERATE }

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Theme theme;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_discovery_mode", nullable = false, length = 10)
    private DiscoveryMode defaultDiscoveryMode;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserSettings() {
    }

    public UserSettings(UUID userId) {
        this.userId = userId;
        this.theme = Theme.SYSTEM;
        this.defaultDiscoveryMode = DiscoveryMode.SEARCH;
    }

    public void update(Theme theme, DiscoveryMode defaultDiscoveryMode) {
        this.theme = theme;
        this.defaultDiscoveryMode = defaultDiscoveryMode;
    }

    public UUID getUserId() {
        return userId;
    }

    public Theme getTheme() {
        return theme;
    }

    public DiscoveryMode getDefaultDiscoveryMode() {
        return defaultDiscoveryMode;
    }
}
