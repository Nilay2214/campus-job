package com.placement.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Parent-row lock anchor per normalized E.164 phone number so concurrent OTP requests
 * serialize across multiple application instances even before any OTP row exists.
 */
@Entity
@Table(name = "phone_otp_locks")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PhoneOtpLock {

    @Id
    @Column(name = "phone_number", nullable = false, length = 32)
    private String phoneNumber;
}
