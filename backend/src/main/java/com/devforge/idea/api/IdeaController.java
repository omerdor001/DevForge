package com.devforge.idea.api;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.devforge.common.security.AuthenticatedUser;
import com.devforge.common.web.ApiException;
import com.devforge.common.web.PageResponse;
import com.devforge.common.web.Paging;
import com.devforge.idea.api.IdeaDtos.IdeaDetailResponse;
import com.devforge.idea.api.IdeaDtos.IdeaSummaryResponse;
import com.devforge.idea.application.IdeaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/ideas")
@Tag(name = "Ideas")
public class IdeaController {

    private final IdeaService ideaService;

    public IdeaController(IdeaService ideaService) {
        this.ideaService = ideaService;
    }

    @GetMapping("/{id}")
    @Operation(summary = "A project idea with all details", description = "404 if it does not exist or belongs "
            + "to another user.")
    public IdeaDetailResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return ideaService.find(user.id(), id)
                .map(IdeaDetailResponse::from)
                .orElseThrow(() -> ApiException.notFound("Idea"));
    }

    @GetMapping
    @Operation(summary = "The user's generated ideas, newest first", description = "`recent=true` is the only "
            + "supported listing today and may be omitted.")
    public PageResponse<IdeaSummaryResponse> list(@AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(defaultValue = "true") boolean recent,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(ideaService.listRecent(user.id(), Paging.page(page), Paging.size(size)),
                IdeaSummaryResponse::from);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete an idea", description = "Also removes it from the library. Variants of it are "
            + "kept.")
    public void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        ideaService.delete(user.id(), id);
    }
}
