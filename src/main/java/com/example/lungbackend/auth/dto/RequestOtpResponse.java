package com.example.lungbackend.auth.dto;

import java.time.Instant;

public record RequestOtpResponse(
        String challengeId,
        String maskedDestination,
        Instant expiresAt,
        Instant resendAvailableAt,
        boolean existingUser
) {
}
