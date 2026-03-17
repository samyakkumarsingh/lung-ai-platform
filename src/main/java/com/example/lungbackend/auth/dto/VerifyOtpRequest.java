package com.example.lungbackend.auth.dto;

import com.example.lungbackend.auth.model.OtpChannel;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.AssertTrue;

public record VerifyOtpRequest(
        @NotBlank @Size(max = 36) String challengeId,
        @NotNull OtpChannel channel,
        @Email @Size(max = 255) String email,
        @Pattern(regexp = "^[+0-9()\\-\\s]{7,20}$", message = "phone must be a valid phone number") String phone,
        @NotBlank @Pattern(regexp = "^\\d+$", message = "otp must contain digits only") String otp
) {
    @AssertTrue(message = "Provide email for EMAIL OTP verification, or phone for PHONE OTP verification.")
    public boolean hasChannelSpecificIdentifier() {
        if (channel == null) {
            return true;
        }

        return switch (channel) {
            case EMAIL -> email != null && !email.isBlank();
            case PHONE -> phone != null && !phone.isBlank();
        };
    }
}
