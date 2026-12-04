package com.devforge.settings;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.devforge.support.ApiClient;
import com.devforge.support.ApiClient.Response;
import com.devforge.support.IntegrationTest;

class SettingsIT extends IntegrationTest {

    @Test
    void newUsersGetDefaultsAndUpdatesPersist() {
        ApiClient client = registeredClient();

        Response defaults = client.get("/api/v1/settings");
        assertThat(defaults.status()).isEqualTo(200);
        assertThat(defaults.body().path("theme").asString()).isEqualTo("SYSTEM");
        assertThat(defaults.body().path("defaultDiscoveryMode").asString()).isEqualTo("SEARCH");

        Response updated = client.put("/api/v1/settings",
                ApiClient.json("theme", "DARK", "defaultDiscoveryMode", "GENERATE"));
        assertThat(updated.status()).isEqualTo(200);

        Response reloaded = client.get("/api/v1/settings");
        assertThat(reloaded.body().path("theme").asString()).isEqualTo("DARK");
        assertThat(reloaded.body().path("defaultDiscoveryMode").asString()).isEqualTo("GENERATE");
    }

    @Test
    void settingsAreScopedToTheCurrentUser() {
        ApiClient alice = registeredClient();
        ApiClient bob = registeredClient();

        alice.put("/api/v1/settings", ApiClient.json("theme", "LIGHT", "defaultDiscoveryMode", "GENERATE"));

        assertThat(bob.get("/api/v1/settings").body().path("theme").asString()).isEqualTo("SYSTEM");
    }

    @Test
    void invalidValuesAreRejected() {
        ApiClient client = registeredClient();

        Response unknownEnum = client.put("/api/v1/settings",
                ApiClient.json("theme", "NEON", "defaultDiscoveryMode", "SEARCH"));
        assertThat(unknownEnum.status()).isEqualTo(400);

        Response missing = client.put("/api/v1/settings", ApiClient.json("theme", "DARK"));
        assertThat(missing.status()).isEqualTo(400);
        assertThat(missing.code()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void requiresAuthentication() {
        Response response = newClient().get("/api/v1/settings");
        assertThat(response.status()).isEqualTo(401);
    }
}
