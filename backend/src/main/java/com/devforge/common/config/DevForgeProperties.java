package com.devforge.common.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Application-specific configuration bound from {@code devforge.*}. Every value can be overridden
 * through environment variables (e.g. {@code DEVFORGE_SECURITY_ALLOWED_ORIGINS}).
 */
@ConfigurationProperties(prefix = "devforge")
public record DevForgeProperties(Security security, RateLimit rateLimit) {

    public record Security(@DefaultValue List<String> allowedOrigins) {
    }

    /**
     * Requests allowed per minute.
     */
    public record RateLimit(
            @DefaultValue("10") int loginPerIpPerMinute,
            @DefaultValue("10") int loginPerEmailPerMinute,
            @DefaultValue("5") int registerPerIpPerMinute) {
    }
}
