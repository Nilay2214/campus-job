package com.placement.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.placement.validation.ValidPassword;
import com.placement.validation.ValidPhoneNumber;
import lombok.Data;

@Data
public class RegisterRequest {
    @NotBlank
    @Size(min = 2, max = 120)
    private String fullName;

    @NotBlank
    @Email
    private String email;

    @ValidPhoneNumber
    private String phoneNumber;

    @NotBlank
    @ValidPassword
    private String password;

    @NotBlank
    private String role;
}
