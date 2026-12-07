package com.placement.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Result / dry-run summary for deterministic demonstration data operations.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DemoDataSeedSummary {
    private String batchId;
    private boolean dryRun;
    private boolean rollback;

    private int targetStudents;
    private int targetRecruiters;
    private int targetCompanies;
    private int targetJobs;
    private int targetApplications;

    private int studentsInserted;
    private int studentProfilesInserted;
    private int recruitersInserted;
    private int companiesInserted;
    private int jobsInserted;
    private int applicationsInserted;

    private int studentsSkippedExisting;
    private int recruitersSkippedExisting;
    private int companiesSkippedExisting;
    private int jobsSkippedExisting;
    private int applicationsSkippedExisting;

    private long deletedApplications;
    private long deletedJobs;
    private long deletedCompanies;
    private long deletedStudentProfiles;
    private long deletedUsers;

    private long genuineUsersCount;
    private long totalDemoUsersAfter;
    private String message;
}
