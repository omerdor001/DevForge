package com.devforge.explore.infra;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.devforge.explore.domain.ExplorationKind;
import com.devforge.explore.domain.ExplorationStatus;
import com.devforge.explore.domain.ProjectExploration;

public interface ProjectExplorationRepository extends JpaRepository<ProjectExploration, UUID> {

    Optional<ProjectExploration> findByIdAndUserId(UUID id, UUID userId);

    long countByUserIdAndStatusIn(UUID userId, Collection<ExplorationStatus> statuses);

    /** Explorations that involve the idea, newest first. */
    @Query("""
            select distinct e from ProjectExploration e join e.ideas link
            where e.userId = :userId and link.ideaId = :ideaId
            order by e.createdAt desc""")
    List<ProjectExploration> findForIdea(@Param("userId") UUID userId, @Param("ideaId") UUID ideaId);

    /** Explorations of one kind that involve the idea, newest first. */
    @Query("""
            select distinct e from ProjectExploration e join e.ideas link
            where e.userId = :userId and link.ideaId = :ideaId and e.kind = :kind
            order by e.createdAt desc""")
    List<ProjectExploration> findForIdea(@Param("userId") UUID userId, @Param("ideaId") UUID ideaId,
            @Param("kind") ExplorationKind kind);

    @Modifying
    @Query("""
            update ProjectExploration e set e.status = com.devforge.explore.domain.ExplorationStatus.FAILED,
                e.errorCode = 'JOB_INTERRUPTED', e.completedAt = :now
            where e.status in (com.devforge.explore.domain.ExplorationStatus.PENDING,
                               com.devforge.explore.domain.ExplorationStatus.RUNNING)""")
    int failInterrupted(@Param("now") Instant now);
}
