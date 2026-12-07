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
public class AdminCompanyDetailDTO {
    private Long id;
    private String name;
    private String industry;
    private String location;
    private String website;
    private String description;
    private String logo;
    private String companySize;
    private LocalDateTime createdAt;
    private Long recruiterId;
    private String recruiterName;
    private String recruiterEmail;
    private long totalJobs;
    private long totalApplications;
    private List<AdminJobDTO> jobs;
}
