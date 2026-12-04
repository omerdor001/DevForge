package com.devforge.roadmap.application;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.roadmap.infra.ProjectRoadmapRepository;

/** Marks roadmap jobs that were running when the application stopped as failed. */
@Component
public class InterruptedRoadmapRecovery {

    private static final Logger log = LoggerFactory.getLogger(InterruptedRoadmapRecovery.class);

    private final ProjectRoadmapRepository roadmaps;
    private final Clock clock;

    public InterruptedRoadmapRecovery(ProjectRoadmapRepository roadmaps, Clock clock) {
        this.roadmaps = roadmaps;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void failInterruptedJobs() {
        int failed = roadmaps.failInterrupted(clock.instant());
        if (failed > 0) {
            log.warn("Marked {} roadmap job(s) interrupted by the previous shutdown as FAILED", failed);
        }
    }
}
