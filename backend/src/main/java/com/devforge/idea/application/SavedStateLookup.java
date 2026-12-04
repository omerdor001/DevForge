package com.devforge.idea.application;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

import com.devforge.idea.application.IdeaViews.SavedState;

/**
 * Tells the idea module which ideas the user saved, without the idea module depending on the
 * library module (which depends on ideas). Implemented by the library.
 */
public interface SavedStateLookup {

    /** Saved state by idea id; ideas that are not saved are absent from the map. */
    Map<UUID, SavedState> find(UUID userId, Collection<UUID> ideaIds);
}
