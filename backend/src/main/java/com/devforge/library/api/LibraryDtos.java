package com.devforge.library.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.devforge.common.domain.ProjectStatus;
import com.devforge.idea.api.IdeaDtos.IdeaSummaryResponse;
import com.devforge.library.application.LibraryService;
import com.devforge.library.application.LibraryViews.SavedProjectView;
import com.devforge.profile.api.ProfileDtos.OptionResponse;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class LibraryDtos {

    private LibraryDtos() {
    }

    @Schema(description = "Omitted fields are left unchanged. An empty notes string clears the notes.")
    public record UpdateSavedProjectRequest(
            @Schema(nullable = true) ProjectStatus status,
            @Schema(nullable = true) Boolean favorite,
            @Schema(nullable = true) @Size(max = LibraryService.MAX_NOTES) String notes,
            @Schema(description = "The version this edit is based on; a stale version returns 409 CONFLICT_VERSION.")
            @NotNull Long version) {
    }

    public record SavedProjectResponse(
            UUID ideaId,
            ProjectStatus status,
            boolean favorite,
            @Schema(nullable = true) String notes,
            long version,
            Instant createdAt,
            Instant updatedAt,
            Instant statusChangedAt,
            IdeaSummaryResponse idea,
            @Schema(nullable = true, description = "Progress of the current roadmap; null without one.")
            RoadmapProgressResponse roadmap) {

        public static SavedProjectResponse from(SavedProjectView v) {
            return new SavedProjectResponse(v.ideaId(), v.status(), v.favorite(), v.notes(), v.version(),
                    v.createdAt(), v.updatedAt(), v.statusChangedAt(), IdeaSummaryResponse.from(v.idea()),
                    v.roadmap() == null ? null : new RoadmapProgressResponse(v.roadmap().roadmapId(),
                            v.roadmap().doneTasks(), v.roadmap().totalTasks(), v.roadmap().percent()));
        }
    }

    @Schema(description = "Summary progress of a roadmap; percent is weighted by effort.")
    public record RoadmapProgressResponse(UUID roadmapId, int doneTasks, int totalTasks, int percent) {
    }

    public record LibraryOptionsResponse(List<OptionResponse> statuses) {
    }
}
