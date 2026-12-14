package com.placement.dto;

import com.placement.validation.SafeHttpUrl;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class StudentProfileRequest {
    @NotBlank(message = "Full name is required")
    @Size(max = 120, message = "Full name must be at most 120 characters")
    private String fullName;

    @Pattern(regexp = "^[0-9]{10}$", message = "Phone must be exactly 10 digits")
    private String phone;

    @Size(max = 100, message = "Department must be at most 100 characters")
    private String department;

    @Size(max = 100, message = "Branch must be at most 100 characters")
    private String branch;

    @DecimalMin(value = "0.0", inclusive = true, message = "CGPA must be at least 0.0")
    @DecimalMax(value = "10.0", inclusive = true, message = "CGPA must be at most 10.0")
    private String cgpa;

    private String resumeUrl;

    @Size(max = 255, message = "Skills must be at most 255 characters")
    private String skills;

    @Pattern(regexp = "^(19|20)\\d{2}$", message = "Graduation year must be a valid 4-digit year")
    private String graduationYear;

    @Size(max = 255, message = "LinkedIn URL must be at most 255 characters")
    @SafeHttpUrl(message = "LinkedIn URL must be a valid http:// or https:// URL")
    private String linkedInUrl;

    @Size(max = 255, message = "GitHub URL must be at most 255 characters")
    @SafeHttpUrl(message = "GitHub URL must be a valid http:// or https:// URL")
    private String githubUrl;

    @Size(max = 255, message = "Portfolio URL must be at most 255 characters")
    @SafeHttpUrl(message = "Portfolio URL must be a valid http:// or https:// URL")
    private String portfolioUrl;

    @Size(max = 255, message = "Address must be at most 255 characters")
    private String address;

    @Size(max = 255, message = "About me must be at most 255 characters")
    private String aboutMe;
}
