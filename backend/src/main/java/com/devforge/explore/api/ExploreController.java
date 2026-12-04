package com.devforge.explore.api;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.devforge.common.security.AuthenticatedUser;
import com.devforge.discovery.api.DiscoveryDtos.DiscoveryRequestResponse;
import com.devforge.discovery.application.DiscoveryView;
import com.devforge.explore.api.ExploreDtos.CompareRequest;
import com.devforge.explore.api.ExploreDtos.ExplorationResponse;
import com.devforge.explore.api.ExploreDtos.ExplorationSummaryResponse;
import com.devforge.explore.api.ExploreDtos.ExploreOptionsResponse;
import com.devforge.explore.api.ExploreDtos.StackExperimentRequest;
import com.devforge.explore.application.ExplorationService;
import com.devforge.explore.application.ExplorationViews.ExplorationView;
import com.devforge.explore.domain.ArchitectureLevel;
import com.devforge.explore.domain.ComplexityRating;
import com.devforge.explore.domain.ComponentType;
import com.devforge.explore.domain.ExplorationKind;
import com.devforge.profile.api.ProfileDtos.OptionResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Explore")
public class ExploreController {

    private final ExplorationService explorationService;

    public ExploreController(ExplorationService explorationService) {
        this.explorationService = explorationService;
    }

    @PostMapping("/explore/compare")
    @Operation(summary = "Compare two or three ideas", description = "Returns 202 with a PENDING exploration; poll "
            + "GET /explorations/{id}. 404 if any idea is not yours.")
    public ResponseEntity<ExplorationResponse> compare(@AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CompareRequest body) {
        return accepted(explorationService.compare(user.id(), body.ideaIds()));
    }

    @PostMapping("/ideas/{ideaId}/architecture-challenge")
    @Operation(summary = "Design the idea at Junior, Mid and Senior architecture levels")
    public ResponseEntity<ExplorationResponse> architecture(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID ideaId) {
        return accepted(explorationService.architectureChallenge(user.id(), ideaId));
    }

    @PostMapping("/ideas/{ideaId}/stack-experiments")
    @Operation(summary = "Compare technology stacks for the idea", description = "Without stacks, three are "
            + "suggested from the idea and your profile.")
    public ResponseEntity<ExplorationResponse> stacks(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID ideaId, @Valid @RequestBody(required = false) StackExperimentRequest body) {
        return accepted(explorationService.stackExperiment(user.id(), ideaId, body == null ? null : body.stacks()));
    }

    @GetMapping("/explore/options")
    @Operation(summary = "Scoring rubrics and labels for exploration results")
    public ExploreOptionsResponse options() {
        return new ExploreOptionsResponse(ExploreOptionsResponse.compare(), ExploreOptionsResponse.stack(),
                OptionResponse.of(ArchitectureLevel.class), OptionResponse.of(ComponentType.class),
                OptionResponse.of(ComplexityRating.class), OptionResponse.of(ExplorationKind.class));
    }

    @GetMapping("/explorations/{explorationId}")
    @Operation(summary = "An exploration with its result")
    public ExplorationResponse get(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID explorationId) {
        return ExplorationResponse.from(explorationService.get(user.id(), explorationId));
    }

    @DeleteMapping("/explorations/{explorationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete an exploration", description = "409 JOB_RUNNING while it is running.")
    public void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID explorationId) {
        explorationService.delete(user.id(), explorationId);
    }

    @GetMapping("/ideas/{ideaId}/explorations")
    @Operation(summary = "Explorations involving the idea, newest first")
    public List<ExplorationSummaryResponse> forIdea(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID ideaId, @RequestParam(required = false) ExplorationKind kind) {
        return explorationService.forIdea(user.id(), ideaId, kind).stream()
                .map(ExplorationSummaryResponse::from)
                .toList();
    }

    @PostMapping("/explorations/{explorationId}/stacks/{stackKey}/adopt")
    @Operation(summary = "Adopt a stack from a stack experiment", description = "Starts alternative versions of "
            + "the idea built with that stack: 202 with a VARIANT discovery request.")
    public ResponseEntity<DiscoveryRequestResponse> adopt(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID explorationId, @PathVariable String stackKey) {
        DiscoveryView view = explorationService.adoptStack(user.id(), explorationId, stackKey);
        return ResponseEntity.accepted()
                .location(URI.create("/api/v1/discovery/requests/" + view.id()))
                .body(DiscoveryRequestResponse.from(view));
    }

    private static ResponseEntity<ExplorationResponse> accepted(ExplorationView view) {
        return ResponseEntity.accepted()
                .location(URI.create("/api/v1/explorations/" + view.id()))
                .body(ExplorationResponse.from(view));
    }
}
