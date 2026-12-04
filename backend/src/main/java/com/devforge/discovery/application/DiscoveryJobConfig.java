package com.devforge.discovery.application;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.discovery.infra.DiscoveryRequestRepository;

/**
 * Bounded executor for AI jobs plus recovery of jobs interrupted by a restart. Jobs run in-process
 * (single instance, see PLAN.md risks); a saturated queue rejects new jobs instead of piling up.
 */
@Configuration(proxyBeanMethods = false)
public class DiscoveryJobConfig {

    public static final String EXECUTOR = "aiJobExecutor";

    @Bean(name = EXECUTOR)
    ThreadPoolTaskExecutor aiJobExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("ai-job-");
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(50);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        return executor;
    }

    @Bean
    InterruptedJobRecovery interruptedJobRecovery(DiscoveryRequestRepository repository, Clock clock) {
        return new InterruptedJobRecovery(repository, clock);
    }

    public static class InterruptedJobRecovery {

        private static final Logger log = LoggerFactory.getLogger(InterruptedJobRecovery.class);

        private final DiscoveryRequestRepository repository;
        private final Clock clock;

        InterruptedJobRecovery(DiscoveryRequestRepository repository, Clock clock) {
            this.repository = repository;
            this.clock = clock;
        }

        @EventListener(ApplicationReadyEvent.class)
        @Transactional
        public void failInterruptedJobs() {
            int failed = repository.failInterrupted(clock.instant());
            if (failed > 0) {
                log.warn("Marked {} discovery job(s) interrupted by the previous shutdown as FAILED", failed);
            }
        }
    }
}
