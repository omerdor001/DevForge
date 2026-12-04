package com.devforge.roadmap.application;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.library.application.RoadmapProgressLookup;
import com.devforge.roadmap.application.RoadmapViews.Progress;
import com.devforge.roadmap.infra.ProjectRoadmapRepository;

@Component
class RoadmapProgressLookupImpl implements RoadmapProgressLookup {

    private final ProjectRoadmapRepository roadmaps;

    RoadmapProgressLookupImpl(ProjectRoadmapRepository roadmaps) {
        this.roadmaps = roadmaps;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, RoadmapProgress> find(UUID userId, Collection<UUID> ideaIds) {
        if (ideaIds.isEmpty()) {
            return Map.of();
        }
        return roadmaps.progressOfCurrent(userId, ideaIds).stream()
                .collect(Collectors.toMap(ProjectRoadmapRepository.ProgressRow::getIdeaId, row -> {
                    Progress p = Progress.of((int) row.getDoneTasks(), (int) row.getTotalTasks(), 0, 0,
                            (int) row.getEffortDone(), (int) row.getEffortTotal());
                    return new RoadmapProgress(row.getRoadmapId(), p.doneTasks(), p.totalTasks(), p.percent());
                }));
    }
}
