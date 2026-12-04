package com.devforge.settings.api;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.devforge.common.security.AuthenticatedUser;
import com.devforge.settings.application.SettingsService;
import com.devforge.settings.application.SettingsService.SettingsView;
import com.devforge.settings.domain.UserSettings.DiscoveryMode;
import com.devforge.settings.domain.UserSettings.Theme;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/v1/settings")
@Tag(name = "Settings")
public class SettingsController {

    private final SettingsService settingsService;

    public SettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    public record SettingsResponse(Theme theme, DiscoveryMode defaultDiscoveryMode) {

        static SettingsResponse from(SettingsView view) {
            return new SettingsResponse(view.theme(), view.defaultDiscoveryMode());
        }
    }

    public record UpdateSettingsRequest(@NotNull Theme theme, @NotNull DiscoveryMode defaultDiscoveryMode) {
    }

    @GetMapping
    @Operation(summary = "The current user's settings")
    public SettingsResponse get(@AuthenticationPrincipal AuthenticatedUser user) {
        return SettingsResponse.from(settingsService.get(user.id()));
    }

    @PutMapping
    @Operation(summary = "Replace the current user's settings")
    public SettingsResponse update(@AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody UpdateSettingsRequest body) {
        return SettingsResponse.from(settingsService.update(user.id(), body.theme(), body.defaultDiscoveryMode()));
    }
}
