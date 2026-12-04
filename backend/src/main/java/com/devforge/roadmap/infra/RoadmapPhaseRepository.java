package com.devforge.roadmap.infra;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.devforge.roadmap.domain.RoadmapPhase;

public interface RoadmapPhaseRepository extends JpaRepository<RoadmapPhase, UUID> {

    List<RoadmapPhase> findByRoadmapIdOrderByPositionAsc(UUID roadmapId);
}
