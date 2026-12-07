package com.placement.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminApplicationDTO {
    private Long id;
    private String status;
    private LocalDateTime appliedAt;
    private Long studentId;
    private Long studentUserId;
    private String studentName;
    private String studentEmail;
    private String collegeName;
    private String branch;
    private String cgpa;
    private boolean hasResume;
    private Long jobId;
    private String jobTitle;
    private String jobStatus;
    private Long recruiterId;
    private Long companyId;
    private String companyName;
    private boolean practiceApplication;
}
