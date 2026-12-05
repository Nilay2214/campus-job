package com.placement.controller;

import com.placement.service.FileStorageService;
import com.placement.service.ResumeAccessService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.nio.charset.StandardCharsets;

/**
 * Secured resume download endpoint.
 *
 * <p>Delegates authorization and safe file resolution to {@link ResumeAccessService}.</p>
 */
@Controller
@RequestMapping("/api/resumes")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Resume Access", description = "Authenticated, authorization-checked resume download endpoint.")
public class ResumeAccessController {

    private final ResumeAccessService resumeAccessService;

    @GetMapping("/student/{studentId}")
    @PreAuthorize("hasAnyRole('STUDENT', 'RECRUITER', 'ADMIN')")
    @Operation(summary = "Download a student's resume (authorized)")
    public ResponseEntity<Resource> getResume(@PathVariable Long studentId) {
        FileStorageService.LoadedResume loaded = resumeAccessService.getAuthorizedResume(studentId);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(loaded.filename(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(loaded.resource());
    }
}
