package com.placement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Safe response DTO for {@link com.placement.entity.StudentProfile}.
 * Exposes student profile attributes and the student's email without returning
 * the raw {@link com.placement.entity.User} JPA entity or lazy Hibernate proxies.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Student profile details")
public class StudentProfileDTO {

    private Long id;
    private String email;
    private String fullName;
    private String phone;
    private String department;
    private String branch;
    private String cgpa;
    private String resumeUrl;
    private String skills;
    private String graduationYear;
    private String linkedInUrl;
    private String githubUrl;
    private String portfolioUrl;
    private String address;
    private String aboutMe;
}
