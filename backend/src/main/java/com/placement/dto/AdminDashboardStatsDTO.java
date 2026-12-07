package com.placement.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Aggregated statistics for the admin dashboard.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminDashboardStatsDTO {
    private long totalStudents;
    private long totalRecruiters;
    private long totalAdmins;
    private long totalCompanies;
    private long totalJobs;
    private long totalApplications;
    private long selectedPlacements;

    // Explicit demonstration dataset counts separated from genuine platform adoption
    private long demoStudents;
    private long demoRecruiters;
    private long demoCompanies;
    private long demoJobs;
    private long demoApplications;
    private long demoSelectedPlacements;

    // Student-submitted practice applications against fictional demo listings
    private long practiceApplications;
    private long practiceSelectedPlacements;
}
