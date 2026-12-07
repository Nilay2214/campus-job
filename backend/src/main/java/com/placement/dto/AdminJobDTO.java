package com.placement.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminJobDTO {
    private Long id;
    private String title;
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
    private Long recruiterId;
    private String recruiterEmail;
    private long applicationCount;
}
