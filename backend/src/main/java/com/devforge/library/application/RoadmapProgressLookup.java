package com.devforge.library.application;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Roadmap progress for library entries, without the library depending on the roadmap module
 * (which depends on the library). Implemented by the roadmap module.
 */
public interface RoadmapProgressLookup {

    /** Progress of the current roadmap per idea; ideas without one are absent. */
    Map<UUID, RoadmapProgress> find(UUID userId, Collection<UUID> ideaIds);

    record RoadmapProgress(UUID roadmapId, int doneTasks, int totalTasks, int percent) {
    }
}
