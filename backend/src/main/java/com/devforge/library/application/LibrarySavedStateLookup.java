package com.devforge.library.application;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.devforge.idea.application.IdeaViews.SavedState;
import com.devforge.idea.application.SavedStateLookup;
import com.devforge.library.domain.SavedProject;
import com.devforge.library.infra.SavedProjectRepository;

@Component
class LibrarySavedStateLookup implements SavedStateLookup {

    private final SavedProjectRepository savedProjects;

    LibrarySavedStateLookup(SavedProjectRepository savedProjects) {
        this.savedProjects = savedProjects;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, SavedState> find(UUID userId, Collection<UUID> ideaIds) {
        if (ideaIds.isEmpty()) {
            return Map.of();
        }
        return savedProjects.findByUserIdAndIdeaIdIn(userId, ideaIds).stream()
                .collect(Collectors.toMap(SavedProject::getIdeaId,
                        s -> new SavedState(s.getStatus(), s.isFavorite(), s.getVersion())));
    }
}
