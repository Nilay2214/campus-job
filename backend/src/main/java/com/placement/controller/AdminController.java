package com.placement.controller;

import com.placement.dto.AdminAnalyticsDTO;
import com.placement.dto.AdminApplicationDTO;
import com.placement.dto.AdminAuditLogDTO;
import com.placement.dto.AdminCompanyDTO;
import com.placement.dto.AdminCompanyDetailDTO;
import com.placement.dto.AdminDashboardStatsDTO;
import com.placement.dto.AdminJobDTO;
import com.placement.dto.AdminJobDetailDTO;
import com.placement.dto.AdminReportDTO;
import com.placement.dto.AdminUserDTO;
import com.placement.dto.AdminUserDetailDTO;
import com.placement.dto.ApplicationDTO;
import com.placement.dto.ApplicationStatusRequest;
import com.placement.dto.UserStatusRequest;
import com.placement.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Admin", description = "Unified administrative endpoints. Requires a valid JWT token with ADMIN role.")
public class AdminController {

    private static final MediaType TEXT_CSV_UTF8 = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final AdminService adminService;

    @GetMapping("/dashboard")
    @Operation(summary = "Unified admin dashboard statistics",
            description = "Returns combined platform statistics across all users, companies, jobs, and applications.")
    public ResponseEntity<AdminDashboardStatsDTO> getDashboardStats() {
        return ResponseEntity.ok(adminService.getDashboardStats());
    }

    @GetMapping("/users")
    @Operation(summary = "List platform users",
            description = "Returns enriched user records with optional role, enabled status, month, and keyword filters.")
    public ResponseEntity<List<AdminUserDTO>> listUsers(
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        return ResponseEntity.ok(adminService.listUsersFiltered(role, status, month, search, sortBy, sortDirection));
    }

    @GetMapping("/users/paged")
    @Operation(summary = "List platform users (paginated)",
            description = "Server-side filtered and paginated list of users across students, recruiters, and admins.")
    public ResponseEntity<Page<AdminUserDTO>> listUsersPaged(
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        return ResponseEntity.ok(adminService.listUsersPaged(
                role, status, month, search, pageNumber, pageSize, sortBy, sortDirection));
    }

    @GetMapping("/users/{id}")
    @Operation(summary = "Get user details",
            description = "Returns safe account details along with student profile/applications or recruiter companies/jobs.")
    public ResponseEntity<AdminUserDetailDTO> getUserDetail(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getUserDetail(id));
    }

    @GetMapping("/users/export")
    @Operation(summary = "Export filtered users CSV")
    public ResponseEntity<byte[]> exportUsersCsv(
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        return csvResponse(adminService.exportUsersCsv(role, status, month, search, sortBy, sortDirection),
                "campusjobs-users-" + LocalDate.now() + ".csv");
    }

    @PatchMapping("/users/{id}/status")
    @Operation(summary = "Enable or disable a user account",
            description = "ADMIN-only. Updates only the enabled flag for real accounts. Non-auth system records remain locked.")
    public ResponseEntity<AdminUserDTO> updateUserStatus(
            @PathVariable Long id,
            @Valid @RequestBody UserStatusRequest request) {
        return ResponseEntity.ok(adminService.updateUserStatus(id, Boolean.TRUE.equals(request.getEnabled())));
    }

    @GetMapping("/companies")
    @Operation(summary = "List platform companies",
            description = "Returns all registered companies with job counts, active job counts, and application counts.")
    public ResponseEntity<List<AdminCompanyDTO>> listCompanies(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        return ResponseEntity.ok(adminService.listCompaniesFiltered(search, sortBy, sortDirection));
    }

    @GetMapping("/companies/paged")
    @Operation(summary = "List platform companies (paginated)",
            description = "Server-side filtered and paginated list of companies.")
    public ResponseEntity<Page<AdminCompanyDTO>> listCompaniesPaged(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        return ResponseEntity.ok(adminService.listCompaniesPaged(search, pageNumber, pageSize, sortBy, sortDirection));
    }

    @GetMapping("/companies/{id}")
    @Operation(summary = "Get company details")
    public ResponseEntity<AdminCompanyDetailDTO> getCompanyDetail(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getCompanyDetail(id));
    }

    @GetMapping("/companies/export")
    @Operation(summary = "Export filtered companies CSV")
    public ResponseEntity<byte[]> exportCompaniesCsv(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        return csvResponse(adminService.exportCompaniesCsv(search, sortBy, sortDirection),
                "campusjobs-companies-" + LocalDate.now() + ".csv");
    }

    @GetMapping("/jobs")
    @Operation(summary = "List all jobs across statuses",
            description = "Returns paginated unified job listings across ACTIVE, CLOSED, and DRAFT statuses.")
    public ResponseEntity<Page<AdminJobDTO>> listJobs(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String employmentType,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long recruiterId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        return ResponseEntity.ok(adminService.listJobs(
                status, employmentType, companyId, recruiterId, search, pageNumber, pageSize, sortBy, sortDirection));
    }

    @GetMapping("/jobs/{id}")
    @Operation(summary = "Get job details (any status)")
    public ResponseEntity<AdminJobDetailDTO> getJobDetail(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getJobDetail(id));
    }

    @GetMapping("/jobs/export")
    @Operation(summary = "Export filtered jobs CSV")
    public ResponseEntity<byte[]> exportJobsCsv(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String employmentType,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long recruiterId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        return csvResponse(adminService.exportJobsCsv(
                        status, employmentType, companyId, recruiterId, search, sortBy, sortDirection),
                "campusjobs-jobs-" + LocalDate.now() + ".csv");
    }

    @GetMapping("/applications")
    @Operation(summary = "List all applications",
            description = "Returns paginated unified applications across all review stages without double counting.")
    public ResponseEntity<Page<AdminApplicationDTO>> listApplications(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long jobId,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long studentUserId,
            @RequestParam(required = false) Long recruiterId,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(defaultValue = "appliedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        return ResponseEntity.ok(adminService.listApplications(
                status, jobId, companyId, studentUserId, recruiterId, month, search,
                pageNumber, pageSize, sortBy, sortDirection));
    }

    @GetMapping("/applications/{id}")
    @Operation(summary = "Get application details")
    public ResponseEntity<AdminApplicationDTO> getApplicationDetail(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getApplicationDetail(id));
    }

    @GetMapping("/applications/export")
    @Operation(summary = "Export filtered applications CSV")
    public ResponseEntity<byte[]> exportApplicationsCsv(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long jobId,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long studentUserId,
            @RequestParam(required = false) Long recruiterId,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "appliedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection) {
        return csvResponse(adminService.exportApplicationsCsv(
                        status, jobId, companyId, studentUserId, recruiterId, month, search, sortBy, sortDirection),
                "campusjobs-applications-" + LocalDate.now() + ".csv");
    }

    @GetMapping("/analytics")
    @Operation(summary = "Unified platform analytics",
            description = "Returns aggregated analytics across all eligible platform records.")
    public ResponseEntity<AdminAnalyticsDTO> getAnalytics() {
        return ResponseEntity.ok(adminService.getAnalytics());
    }

    @GetMapping("/reports")
    @Operation(summary = "Unified platform reports",
            description = "Returns aggregated report summaries with top jobs and companies across the platform.")
    public ResponseEntity<AdminReportDTO> getReport() {
        return ResponseEntity.ok(adminService.getReport());
    }

    @GetMapping("/reports/export")
    @Operation(summary = "Export unified platform summary report CSV")
    public ResponseEntity<byte[]> exportReportCsv() {
        return csvResponse(adminService.exportReportCsv(),
                "campusjobs-admin-report-" + LocalDate.now() + ".csv");
    }

    @GetMapping("/audit-logs")
    @Operation(summary = "Audit logs",
            description = "Returns a lightweight audit trail derived from sourcing entities.")
    public ResponseEntity<List<AdminAuditLogDTO>> getAuditLogs() {
        return ResponseEntity.ok(adminService.getAuditLogs());
    }

    @PatchMapping("/practice-applications/{applicationId}/status")
    @Operation(summary = "Simulate status update for a practice application",
            description = "ADMIN-only. Updates status ONLY for practice applications without affecting genuine recruiter metrics or sending notifications.")
    public ResponseEntity<ApplicationDTO> updatePracticeApplicationStatus(
            @PathVariable Long applicationId,
            @Valid @RequestBody ApplicationStatusRequest request) {
        return ResponseEntity.ok(adminService.updatePracticeApplicationStatus(applicationId, request.getStatus()));
    }

    private ResponseEntity<byte[]> csvResponse(String csvContent, String filename) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(TEXT_CSV_UTF8)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(csvContent.getBytes(StandardCharsets.UTF_8));
    }
}
