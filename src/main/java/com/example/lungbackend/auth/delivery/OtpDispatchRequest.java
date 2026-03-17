package com.example.lungbackend.auth.delivery;

import java.time.Instant;

import com.example.lungbackend.auth.model.OtpChannel;

public record OtpDispatchRequest(
        OtpChannel channel,
        String destination,
        String maskedDestination,
        String otp,
        Instant expiresAt
) {
}
