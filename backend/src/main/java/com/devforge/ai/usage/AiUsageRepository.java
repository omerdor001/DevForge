package com.devforge.ai.usage;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiUsageRepository extends JpaRepository<AiUsage, UUID> {

    @Query("""
            select coalesce(sum(u.inputTokens + u.outputTokens), 0) from AiUsage u
            where u.userId = :userId and u.createdAt >= :since""")
    long sumTokensSince(@Param("userId") UUID userId, @Param("since") Instant since);

    long countByReferenceId(UUID referenceId);
}
