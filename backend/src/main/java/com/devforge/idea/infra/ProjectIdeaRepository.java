package com.devforge.idea.infra;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.devforge.idea.domain.ProjectIdea;

public interface ProjectIdeaRepository extends JpaRepository<ProjectIdea, UUID> {

    Optional<ProjectIdea> findByIdAndUserId(UUID id, UUID userId);

    boolean existsByIdAndUserId(UUID id, UUID userId);

    List<ProjectIdea> findByDiscoveryRequestIdAndUserIdOrderByRankAsc(UUID discoveryRequestId, UUID userId);

    Page<ProjectIdea> findByUserId(UUID userId, Pageable pageable);

    /** Lightweight titles for history entries, ordered by rank within each request. */
    @Query("""
            select i.discoveryRequestId as requestId, i.title as title from ProjectIdea i
            where i.discoveryRequestId in :requestIds order by i.rank""")
    List<RequestIdeaTitle> findTitlesByDiscoveryRequestIds(@Param("requestIds") Collection<UUID> requestIds);

    interface RequestIdeaTitle {
        UUID getRequestId();

        String getTitle();
    }

    /**
     * Unlinks the request's saved ideas so they survive when the request is deleted (its other
     * ideas are removed by the {@code ON DELETE CASCADE} on {@code discovery_request_id}).
     */
    @Modifying
    @Query(value = """
            update project_ideas set discovery_request_id = null
            where discovery_request_id = :requestId
              and id in (select idea_id from saved_projects where user_id = :userId)""", nativeQuery = true)
    int detachSavedIdeas(@Param("userId") UUID userId, @Param("requestId") UUID requestId);
}
