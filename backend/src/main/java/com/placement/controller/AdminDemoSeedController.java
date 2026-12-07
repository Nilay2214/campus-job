package com.placement.controller;

import com.placement.demo.DemoDataSeedService;
import com.placement.dto.DemoDataSeedSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Explicitly feature-flagged, ADMIN-only operational endpoints for dry-run inspection,
 * deterministic seeding, and batch rollback of fictional demonstration datasets.
 *
 * <p>Disabled by default ({@code DEMO_SEED_ENDPOINT_ENABLED=false}) so normal deployments
 * keep mutation paths inert until temporarily authorized by an administrator.</p>
 */
@RestController
@RequestMapping("/api/admin/demo-seed")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Admin Demo Seed", description = "Feature-flagged administrative demonstration data lifecycle endpoints.")
public class AdminDemoSeedController {

    private final DemoDataSeedService demoDataSeedService;

    @Value("${app.demo-seed.endpoint-enabled:false}")
    private boolean endpointEnabled;

    @GetMapping("/dry-run")
    @Operation(summary = "Preview deterministic demo dataset inserts (read-only)")
    public ResponseEntity<DemoDataSeedSummary> dryRun(@RequestParam(required = false) String batchId) {
        return ResponseEntity.ok(demoDataSeedService.dryRun(batchId));
    }

    @PostMapping("/execute")
    @Operation(summary = "Execute deterministic demo dataset seed (requires feature flag enabled)")
    public ResponseEntity<?> execute(@RequestParam(required = false) String batchId) {
        if (!endpointEnabled) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                    "error", "Demo seeding endpoint is disabled. Set DEMO_SEED_ENDPOINT_ENABLED=true temporarily to authorize execution."
            ));
        }
        return ResponseEntity.ok(demoDataSeedService.executeSeed(batchId));
    }

    @DeleteMapping("/rollback/{batchId}")
    @Operation(summary = "Rollback a specific demo batch strictly where is_demo_data=true")
    public ResponseEntity<?> rollback(@PathVariable String batchId) {
        if (!endpointEnabled) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                    "error", "Demo rollback endpoint is disabled. Set DEMO_SEED_ENDPOINT_ENABLED=true temporarily to authorize execution."
            ));
        }
        return ResponseEntity.ok(demoDataSeedService.rollbackBatch(batchId));
    }
}
