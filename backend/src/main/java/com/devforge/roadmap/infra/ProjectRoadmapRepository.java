package com.devforge.roadmap.infra;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.devforge.roadmap.domain.ProjectRoadmap;
import com.devforge.roadmap.domain.RoadmapStatus;

public interface ProjectRoadmapRepository extends JpaRepository<ProjectRoadmap, UUID> {

    Optional<ProjectRoadmap> findByIdAndUserId(UUID id, UUID userId);

    Optional<ProjectRoadmap> findByIdeaIdAndUserIdAndCurrentTrue(UUID ideaId, UUID userId);

    List<ProjectRoadmap> findByIdeaIdAndUserIdOrderByVersionNoDesc(UUID ideaId, UUID userId);

    boolean existsByIdeaIdAndStatusIn(UUID ideaId, Collection<RoadmapStatus> statuses);

    long countByUserIdAndStatusIn(UUID userId, Collection<RoadmapStatus> statuses);

    @Query("select coalesce(max(r.versionNo), 0) from ProjectRoadmap r where r.ideaId = :ideaId")
    int maxVersionNo(@Param("ideaId") UUID ideaId);

    /** Fails jobs that were in flight when the application stopped (single-instance job runner). */
    @Modifying
    @Query("""
            update ProjectRoadmap r set r.status = com.devforge.roadmap.domain.RoadmapStatus.FAILED,
                r.errorCode = 'JOB_INTERRUPTED', r.completedAt = :now
            where r.status in (com.devforge.roadmap.domain.RoadmapStatus.PENDING,
                               com.devforge.roadmap.domain.RoadmapStatus.RUNNING)""")
    int failInterrupted(@Param("now") Instant now);

    /** Progress of the current roadmaps of the given ideas; SKIPPED tasks are left out. */
    @Query(value = """
            select r.idea_id as ideaId, r.id as roadmapId,
                   count(t.id) as totalTasks,
                   count(t.id) filter (where t.status = 'DONE') as doneTasks,
                   coalesce(sum(t.effort_hours), 0) as effortTotal,
                   coalesce(sum(t.effort_hours) filter (where t.status = 'DONE'), 0) as effortDone
            from project_roadmaps r
            left join roadmap_tasks t on t.roadmap_id = r.id and t.status <> 'SKIPPED'
            where r.user_id = :userId and r.is_current and r.idea_id in (:ideaIds)
            group by r.idea_id, r.id""", nativeQuery = true)
    List<ProgressRow> progressOfCurrent(@Param("userId") UUID userId, @Param("ideaIds") Collection<UUID> ideaIds);

    interface ProgressRow {
        UUID getIdeaId();

        UUID getRoadmapId();

        long getTotalTasks();

        long getDoneTasks();

        long getEffortTotal();

        long getEffortDone();
    }
}
