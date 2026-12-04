package com.devforge.discovery.api;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.devforge.common.security.AuthenticatedUser;
import com.devforge.discovery.api.DiscoveryDtos.DiscoveryRequestResponse;
import com.devforge.discovery.api.DiscoveryDtos.VariantRequest;
import com.devforge.discovery.application.DiscoveryService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Lives in the discovery module because a variant run is a discovery request of mode VARIANT. */
@RestController
@Tag(name = "Ideas")
public class IdeaVariantController {

    private final DiscoveryService discoveryService;

    public IdeaVariantController(DiscoveryService discoveryService) {
        this.discoveryService = discoveryService;
    }

    @PostMapping("/api/v1/ideas/{id}/variants")
    @Operation(summary = "Generate alternative versions of an idea", description = "Returns 202 with a PENDING "
            + "discovery request (mode VARIANT); poll GET /discovery/requests/{id}. The body is optional.")
    public ResponseEntity<DiscoveryRequestResponse> variants(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id, @Valid @RequestBody(required = false) VariantRequest body) {
        return DiscoveryController.accepted(
                discoveryService.variants(user.id(), id, body == null ? null : body.instruction()));
    }
}
