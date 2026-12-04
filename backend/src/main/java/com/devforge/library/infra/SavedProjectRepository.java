package com.devforge.library.infra;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.devforge.library.domain.SavedProject;

public interface SavedProjectRepository extends JpaRepository<SavedProject, UUID>,
        JpaSpecificationExecutor<SavedProject> {

    @Query("select s from SavedProject s where s.userId = :userId and s.idea.id = :ideaId")
    Optional<SavedProject> findByUserIdAndIdeaId(@Param("userId") UUID userId, @Param("ideaId") UUID ideaId);

    @Query("select s from SavedProject s where s.userId = :userId and s.idea.id in :ideaIds")
    List<SavedProject> findByUserIdAndIdeaIdIn(@Param("userId") UUID userId,
            @Param("ideaIds") Collection<UUID> ideaIds);

    /** Idempotent save: a concurrent duplicate hits the unique constraint and is ignored. */
    @Modifying
    @Query(value = """
            insert into saved_projects (id, user_id, idea_id)
            values (:id, :userId, :ideaId)
            on conflict (user_id, idea_id) do nothing""", nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("userId") UUID userId, @Param("ideaId") UUID ideaId);

    @Modifying
    @Query("delete from SavedProject s where s.userId = :userId and s.idea.id = :ideaId")
    int deleteByUserIdAndIdeaId(@Param("userId") UUID userId, @Param("ideaId") UUID ideaId);
}
