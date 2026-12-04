package com.devforge.discovery.infra;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.devforge.discovery.domain.DiscoveryMode;
import com.devforge.discovery.domain.DiscoveryRequest;
import com.devforge.discovery.domain.DiscoveryStatus;

public interface DiscoveryRequestRepository extends JpaRepository<DiscoveryRequest, UUID> {

    Optional<DiscoveryRequest> findByIdAndUserId(UUID id, UUID userId);

    Page<DiscoveryRequest> findByUserId(UUID userId, Pageable pageable);

    Page<DiscoveryRequest> findByUserIdAndMode(UUID userId, DiscoveryMode mode, Pageable pageable);

    long countByUserIdAndStatusIn(UUID userId, Collection<DiscoveryStatus> statuses);

    /** Fails jobs that were in flight when the application stopped (single-instance job runner). */
    @Modifying
    @Query("""
            update DiscoveryRequest r set r.status = com.devforge.discovery.domain.DiscoveryStatus.FAILED,
                r.errorCode = 'JOB_INTERRUPTED', r.completedAt = :now
            where r.status in (com.devforge.discovery.domain.DiscoveryStatus.PENDING,
                               com.devforge.discovery.domain.DiscoveryStatus.RUNNING)""")
    int failInterrupted(@Param("now") Instant now);
}
