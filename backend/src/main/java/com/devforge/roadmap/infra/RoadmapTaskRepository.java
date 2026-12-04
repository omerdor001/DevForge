package com.devforge.roadmap.infra;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.devforge.roadmap.domain.RoadmapTask;

public interface RoadmapTaskRepository extends JpaRepository<RoadmapTask, UUID> {

    List<RoadmapTask> findByRoadmapIdOrderByPositionAsc(UUID roadmapId);

    List<RoadmapTask> findByPhaseIdOrderByPositionAsc(UUID phaseId);
}
