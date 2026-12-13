package com.devforge.housekeeping;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code devforge.housekeeping.*}.
 *
 * @param unsavedIdeaRetention how long ideas nobody saved are kept; {@code 0} (default) keeps them
 *                             forever. Ideas with a roadmap or mentor conversation always stay.
 * @param cron                 when the daily clean-up runs (server time zone)
 */
@ConfigurationProperties(prefix = "devforge.housekeeping")
public record HousekeepingProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("0s") Duration unsavedIdeaRetention,
        @DefaultValue("0 30 3 * * *") String cron) {
}
