package com.placement.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Safe user representation for unified admin user, student, and recruiter management.
 * Never exposes passwords, unmasked OTP/token data, or secrets.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminUserDTO {
    private Long id;
    private String fullName;
    private String email;
    private String role;
    private boolean enabled;
    private boolean emailVerified;
    private boolean phoneVerified;
    private String maskedPhone;
    private boolean demoData;
    private String demoBatchId;
    private LocalDateTime createdAt;

    // Student enrichment fields (populated when role == STUDENT)
    private Long studentProfileId;
    private String collegeName;
    private String department;
    private String branch;
    private String graduationYear;
    private Integer profileCompletionPercent;
    private long applicationCount;

    // Recruiter enrichment fields (populated when role == RECRUITER)
    private Long companyId;
    private String companyName;
    private long jobsPostedCount;
    private long applicationsReceivedCount;
}
