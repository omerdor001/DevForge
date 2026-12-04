package com.devforge.library.api;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.devforge.common.domain.ProjectStatus;
import com.devforge.common.security.AuthenticatedUser;
import com.devforge.common.web.PageResponse;
import com.devforge.common.web.Paging;
import com.devforge.idea.domain.Difficulty;
import com.devforge.library.api.LibraryDtos.LibraryOptionsResponse;
import com.devforge.library.api.LibraryDtos.SavedProjectResponse;
import com.devforge.library.api.LibraryDtos.UpdateSavedProjectRequest;
import com.devforge.library.application.LibraryService;
import com.devforge.library.application.LibraryViews.LibraryQuery;
import com.devforge.library.application.LibraryViews.LibrarySort;
import com.devforge.library.application.LibraryViews.SavedProjectUpdate;
import com.devforge.profile.api.ProfileDtos.OptionResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/saved-projects")
@Tag(name = "Library")
public class LibraryController {

    private final LibraryService libraryService;

    public LibraryController(LibraryService libraryService) {
        this.libraryService = libraryService;
    }

    @GetMapping
    @Operation(summary = "Search and filter the library", description = "All filters are optional and combine "
            + "with AND. `status` may be repeated.")
    public PageResponse<SavedProjectResponse> list(@AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) List<ProjectStatus> status,
            @RequestParam(required = false) Boolean favorite,
            @RequestParam(required = false) Difficulty difficulty,
            @Parameter(description = "Technology name or slug, e.g. `Spring Boot`.")
            @RequestParam(required = false) String tech,
            @Parameter(description = "Text contained in the title or summary.")
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "UPDATED") LibrarySort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        LibraryQuery query = new LibraryQuery(status == null ? List.of() : status, favorite, difficulty, tech, q,
                sort, Paging.page(page), Paging.size(size));
        return PageResponse.of(libraryService.list(user.id(), query), SavedProjectResponse::from);
    }

    @GetMapping("/options")
    @Operation(summary = "Selectable project statuses")
    public LibraryOptionsResponse options() {
        return new LibraryOptionsResponse(OptionResponse.of(ProjectStatus.class));
    }

    @GetMapping("/{ideaId}")
    @Operation(summary = "The library entry of an idea", description = "404 if the idea is not saved.")
    public SavedProjectResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID ideaId) {
        return SavedProjectResponse.from(libraryService.get(user.id(), ideaId));
    }

    @PutMapping("/{ideaId}")
    @Operation(summary = "Save an idea (idempotent)", description = "Saving an already saved idea returns the "
            + "existing entry unchanged.")
    public SavedProjectResponse save(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID ideaId) {
        return SavedProjectResponse.from(libraryService.save(user.id(), ideaId));
    }

    @PatchMapping("/{ideaId}")
    @Operation(summary = "Change status, favorite or notes", description = "Requires the current `version`.")
    public SavedProjectResponse update(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID ideaId,
            @Valid @RequestBody UpdateSavedProjectRequest body) {
        return SavedProjectResponse.from(libraryService.update(user.id(), ideaId,
                new SavedProjectUpdate(body.status(), body.favorite(), body.notes(), body.version())));
    }

    @DeleteMapping("/{ideaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove an idea from the library (idempotent)", description = "The idea itself is kept.")
    public void unsave(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID ideaId) {
        libraryService.unsave(user.id(), ideaId);
    }
}
