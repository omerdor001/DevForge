package com.devforge.explore.application;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.explore.infra.ProjectExplorationRepository;

/** Marks exploration jobs that were running when the application stopped as failed. */
@Component
public class InterruptedExplorationRecovery {

    private static final Logger log = LoggerFactory.getLogger(InterruptedExplorationRecovery.class);

    private final ProjectExplorationRepository explorations;
    private final Clock clock;

    public InterruptedExplorationRecovery(ProjectExplorationRepository explorations, Clock clock) {
        this.explorations = explorations;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void failInterruptedJobs() {
        int failed = explorations.failInterrupted(clock.instant());
        if (failed > 0) {
            log.warn("Marked {} exploration job(s) interrupted by the previous shutdown as FAILED", failed);
        }
    }
}
