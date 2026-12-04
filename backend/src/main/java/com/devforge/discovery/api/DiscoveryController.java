package com.devforge.discovery.api;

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

import com.devforge.common.domain.ProjectDuration;
import com.devforge.common.security.AuthenticatedUser;
import com.devforge.common.web.PageResponse;
import com.devforge.common.web.Paging;
import com.devforge.discovery.api.DiscoveryDtos.DiscoveryHistoryItemResponse;
import com.devforge.discovery.api.DiscoveryDtos.DiscoveryOptionsResponse;
import com.devforge.discovery.api.DiscoveryDtos.DiscoveryRequestResponse;
import com.devforge.discovery.api.DiscoveryDtos.RefineRequest;
import com.devforge.discovery.api.DiscoveryDtos.SearchRequest;
import com.devforge.discovery.application.DiscoveryService;
import com.devforge.discovery.application.DiscoveryView;
import com.devforge.discovery.domain.DiscoveryMode;
import com.devforge.discovery.domain.MustInclude;
import com.devforge.discovery.domain.TeamSize;
import com.devforge.discovery.domain.TechnologyPreference;
import com.devforge.discovery.domain.WizardConfig;
import com.devforge.idea.domain.Complexity;
import com.devforge.idea.domain.Difficulty;
import com.devforge.idea.domain.ProjectType;
import com.devforge.profile.api.ProfileDtos.OptionResponse;
import com.devforge.profile.domain.ProjectOrientation;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/discovery")
@Tag(name = "Discovery")
public class DiscoveryController {

    static final List<String> EXAMPLE_QUERIES = List.of(
            "I want to build an advanced Java Spring Boot project involving AI agents.",
            "Give me a real-world automation tool that I can personally use.",
            "I want to practice microservices, Kafka, Redis, and Docker.",
            "Suggest an interesting full-stack project that solves a real-world problem.",
            "I want an advanced project that I can complete in two weeks.",
            "Give me a project involving computer vision and machine learning.",
            "Suggest a developer tool that could become a SaaS product.");

    private final DiscoveryService discoveryService;

    public DiscoveryController(DiscoveryService discoveryService) {
        this.discoveryService = discoveryService;
    }

    @PostMapping("/search")
    @Operation(summary = "Start a natural-language search", description = "Returns 202 with a PENDING request; "
            + "poll GET /discovery/requests/{id}.")
    public ResponseEntity<DiscoveryRequestResponse> search(@AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody SearchRequest body) {
        return accepted(discoveryService.search(user.id(), body.query(), body.filters()));
    }

    @PostMapping("/generate")
    @Operation(summary = "Start the guided generator", description = "Null fields mean \"let AI recommend\".")
    public ResponseEntity<DiscoveryRequestResponse> generate(@AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody WizardConfig body) {
        return accepted(discoveryService.generate(user.id(), body));
    }

    @PostMapping("/surprise")
    @Operation(summary = "Generate interesting ideas from the profile alone")
    public ResponseEntity<DiscoveryRequestResponse> surprise(@AuthenticationPrincipal AuthenticatedUser user) {
        return accepted(discoveryService.surprise(user.id()));
    }

    @PostMapping("/requests/{id}/refine")
    @Operation(summary = "Refine a completed request without starting over")
    public ResponseEntity<DiscoveryRequestResponse> refine(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id, @Valid @RequestBody RefineRequest body) {
        return accepted(discoveryService.refine(user.id(), id, body.instruction(), body.filters()));
    }

    @GetMapping("/requests")
    @Operation(summary = "History of searches and generations, newest first")
    public PageResponse<DiscoveryHistoryItemResponse> history(@AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) DiscoveryMode mode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(discoveryService.history(user.id(), mode, Paging.page(page), Paging.size(size)),
                DiscoveryHistoryItemResponse::from);
    }

    @DeleteMapping("/requests/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a history entry", description = "Its ideas are deleted too, except saved ones. "
            + "409 JOB_RUNNING while the request is still running.")
    public void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        discoveryService.delete(user.id(), id);
    }

    @GetMapping("/requests/{id}")
    @Operation(summary = "Status, interpretation, assumptions and ranked ideas of a request")
    public DiscoveryRequestResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return DiscoveryRequestResponse.from(discoveryService.get(user.id(), id));
    }

    @GetMapping("/options")
    @Operation(summary = "Selectable values for filters and the generator, plus example searches")
    public DiscoveryOptionsResponse options() {
        return new DiscoveryOptionsResponse(
                OptionResponse.of(Difficulty.class),
                OptionResponse.of(ProjectDuration.class),
                OptionResponse.of(ProjectType.class),
                OptionResponse.of(Complexity.class),
                OptionResponse.of(TechnologyPreference.class),
                OptionResponse.of(TeamSize.class),
                OptionResponse.of(ProjectOrientation.class),
                OptionResponse.of(MustInclude.class),
                EXAMPLE_QUERIES);
    }

    static ResponseEntity<DiscoveryRequestResponse> accepted(DiscoveryView view) {
        return ResponseEntity.accepted()
                .location(URI.create("/api/v1/discovery/requests/" + view.id()))
                .body(DiscoveryRequestResponse.from(view));
    }
}
