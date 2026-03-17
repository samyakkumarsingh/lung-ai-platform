package com.example.lungbackend.auth.service;

import com.example.lungbackend.auth.model.IdentifierType;
import com.example.lungbackend.auth.model.OtpChannel;

public record IdentifierDetails(
        String normalizedValue,
        String maskedValue,
        IdentifierType type,
        OtpChannel channel
) {
}
