package com.devforge.common.github;

import java.time.Duration;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code devforge.github.*}: the token used to create issues when a roadmap is exported.
 *
 * @param token  a fine-grained personal access token with "Issues: read and write" on the target
 *               repositories (GITHUB_TOKEN); without it the GitHub export is disabled
 * @param apiUrl REST API root; change it only for GitHub Enterprise Server or tests
 */
@ConfigurationProperties(prefix = "devforge.github")
public record GitHubProperties(
        @Nullable String token,
        @DefaultValue("https://api.github.com") String apiUrl,
        @DefaultValue("5s") Duration connectTimeout,
        @DefaultValue("20s") Duration readTimeout) {

    public boolean configured() {
        return token != null && !token.isBlank();
    }
}
