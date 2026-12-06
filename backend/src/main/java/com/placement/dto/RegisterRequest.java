package com.placement.dto;

import com.placement.validation.ValidPassword;
import com.placement.validation.ValidPhoneNumber;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class RegisterRequest {
    // Full name is optional for backward compatibility: existing clients that
    // register without a fullName must not be rejected. New registrants should
    // provide it (frontend collects it), but enforcement is lenient here.
    private String fullName;

    @NotBlank
    @Email
    private String email;

    @NotBlank(message = "Mobile number is required")
    @ValidPhoneNumber
    private String phoneNumber;

    @NotBlank(message = "Password is required")
    @ValidPassword
    private String password;

    @NotBlank
    private String role;
}
