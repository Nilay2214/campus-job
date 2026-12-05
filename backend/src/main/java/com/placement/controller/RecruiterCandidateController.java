package com.placement.controller;

import com.placement.dto.ApplicationDTO;
import com.placement.service.RecruiterApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Recruiter-facing candidate details endpoint.
 * Verifies that the requested candidate has applied to at least one job owned by
 * the authenticated recruiter before returning scoped application/candidate data.
 */
@RestController
@RequestMapping("/api/recruiters/candidates")
@RequiredArgsConstructor
@PreAuthorize("hasRole('RECRUITER')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Recruiter Candidates", description = "Ownership-checked candidate details for recruiters.")
public class RecruiterCandidateController {

    private final RecruiterApplicationService recruiterApplicationService;

    @GetMapping("/{studentId}")
    @Operation(summary = "Get candidate applications for jobs owned by the recruiter")
    public ResponseEntity<List<ApplicationDTO>> getCandidateApplications(@PathVariable Long studentId) {
        return ResponseEntity.ok(recruiterApplicationService.getCandidateApplications(studentId));
    }
}
