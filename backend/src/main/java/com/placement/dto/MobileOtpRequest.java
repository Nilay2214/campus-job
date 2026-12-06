package com.placement.dto;

import com.placement.validation.ValidPhoneNumber;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MobileOtpRequest {

    @NotBlank(message = "Phone number is required")
    @ValidPhoneNumber
    private String phoneNumber;
}
