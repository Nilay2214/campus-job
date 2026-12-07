package com.placement.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminJobDetailDTO {
    private Long id;
    private String title;
    private String description;
    private String eligibility;
    private String requiredSkills;
    private String location;
    private String employmentType;
    private String workMode;
    private String experience;
    private BigDecimal salaryMin;
    private BigDecimal salaryMax;
    private LocalDateTime deadline;
    private String status;
    private LocalDateTime createdAt;
    private Long companyId;
    private String companyName;
    private String companyLocation;
    private Long recruiterId;
    private String recruiterName;
    private String recruiterEmail;
    private long applicationCount;
    private List<AdminApplicationDTO> applications;
}
