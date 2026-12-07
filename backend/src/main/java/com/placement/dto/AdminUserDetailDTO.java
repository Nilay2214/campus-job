package com.placement.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminUserDetailDTO {
    private Long id;
    private String fullName;
    private String email;
    private String role;
    private boolean enabled;
    private boolean emailVerified;
    private boolean phoneVerified;
    private boolean demoData;
    private LocalDateTime createdAt;
    private StudentSummary studentProfile;
    private List<AdminApplicationDTO> applications;
    private List<AdminCompanyDTO> companies;
    private List<AdminJobDTO> jobs;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class StudentSummary {
        private Long profileId;
        private String department;
        private String branch;
        private String cgpa;
        private String graduationYear;
        private String collegeName;
        private String preferredRole;
        private String skills;
        private String address;
        private boolean hasResume;
        private long applicationCount;
    }
}
