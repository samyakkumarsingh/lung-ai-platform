package com.example.lungbackend.auth.dto;

import com.example.lungbackend.auth.model.OtpChannel;
import com.example.lungbackend.auth.model.UserRole;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.AssertTrue;

public record RequestOtpRequest(
        @NotNull OtpChannel channel,
        @Email @Size(max = 255) String email,
        @Pattern(regexp = "^[+0-9()\\-\\s]{7,20}$", message = "phone must be a valid phone number") String phone,
        @Size(max = 120) String name,
        UserRole role
) {
    @AssertTrue(message = "Provide email for EMAIL OTP requests, or phone for PHONE OTP requests.")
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
