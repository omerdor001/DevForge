package com.devforge.housekeeping;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Runs {@link HousekeepingService} daily. Disable with {@code HOUSEKEEPING_ENABLED=false}. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(HousekeepingProperties.class)
@ConditionalOnProperty(prefix = "devforge.housekeeping", name = "enabled", havingValue = "true",
        matchIfMissing = true)
public class HousekeepingJob {

    private final HousekeepingService service;
    private final HousekeepingProperties properties;
    private final Clock clock;

    public HousekeepingJob(HousekeepingService service, HousekeepingProperties properties, Clock clock) {
        this.service = service;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(cron = "${devforge.housekeeping.cron:0 30 3 * * *}")
    public void run() {
        var retention = properties.unsavedIdeaRetention();
        service.run(retention.isZero() || retention.isNegative() ? null : clock.instant().minus(retention));
    }
}
