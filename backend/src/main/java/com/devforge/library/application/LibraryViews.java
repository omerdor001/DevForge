package com.devforge.library.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.devforge.common.domain.ProjectStatus;
import com.devforge.idea.application.IdeaViews.IdeaSummaryView;
import com.devforge.idea.domain.Difficulty;
import com.devforge.library.application.RoadmapProgressLookup.RoadmapProgress;

/** Commands and read models of the library module. */
public final class LibraryViews {

    private LibraryViews() {
    }

    public record SavedProjectView(
            UUID ideaId,
            ProjectStatus status,
            boolean favorite,
            @Nullable String notes,
            long version,
            Instant createdAt,
            Instant updatedAt,
            Instant statusChangedAt,
            IdeaSummaryView idea,
            @Nullable RoadmapProgress roadmap) {
    }

    /** A partial update; {@code null} fields are left unchanged, blank notes clear the notes. */
    public record SavedProjectUpdate(
            @Nullable ProjectStatus status,
            @Nullable Boolean favorite,
            @Nullable String notes,
            long version) {
    }

    public enum LibrarySort {
        /** Most recently changed first (default). */
        UPDATED,
        /** Most recently saved first. */
        CREATED,
        /** Alphabetical by idea title. */
        TITLE
    }

    /** Library search; every criterion is optional and they combine with AND. */
    public record LibraryQuery(
            List<ProjectStatus> statuses,
            @Nullable Boolean favorite,
            @Nullable Difficulty difficulty,
            @Nullable String technology,
            @Nullable String text,
            LibrarySort sort,
            int page,
            int size) {
    }
}
