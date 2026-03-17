package com.example.lungbackend.auth.dto;

import com.example.lungbackend.auth.model.UserRole;

public record UserProfileResponse(
        String id,
        String name,
        String email,
        String phone,
        UserRole role
) {
}
