package com.example.lungbackend.auth.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.lungbackend.auth.dto.AuthTokenResponse;
import com.example.lungbackend.auth.dto.RequestOtpRequest;
import com.example.lungbackend.auth.dto.RequestOtpResponse;
import com.example.lungbackend.auth.dto.UserProfileResponse;
import com.example.lungbackend.auth.dto.VerifyOtpRequest;
import com.example.lungbackend.auth.service.AuthService;
import com.example.lungbackend.security.AuthenticatedUserPrincipal;

import jakarta.validation.Valid;

/**
 * Authentication controller providing OTP-based login and registration.
 * Exposed at both {@code /api/v1/auth} and {@code /api/auth} for backward compatibility.
 */
@Validated
@RestController
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    // ── OTP Request ──────────────────────────────────────────────

    @PostMapping("/api/v1/auth/otp/request")
    public ResponseEntity<RequestOtpResponse> requestOtpV1(@Valid @RequestBody RequestOtpRequest request) {
        return ResponseEntity.ok(authService.requestOtp(request));
    }

    @PostMapping("/api/auth/otp/request")
    public ResponseEntity<RequestOtpResponse> requestOtp(@Valid @RequestBody RequestOtpRequest request) {
        return ResponseEntity.ok(authService.requestOtp(request));
    }

    // ── OTP Verify ───────────────────────────────────────────────

    @PostMapping("/api/v1/auth/otp/verify")
    public ResponseEntity<AuthTokenResponse> verifyOtpV1(@Valid @RequestBody VerifyOtpRequest request) {
        return ResponseEntity.ok(authService.verifyOtp(request));
    }

    @PostMapping("/api/auth/otp/verify")
    public ResponseEntity<AuthTokenResponse> verifyOtp(@Valid @RequestBody VerifyOtpRequest request) {
        return ResponseEntity.ok(authService.verifyOtp(request));
    }

    // ── Current User ─────────────────────────────────────────────

    @GetMapping("/api/v1/auth/me")
    public ResponseEntity<UserProfileResponse> currentUserV1(@AuthenticationPrincipal AuthenticatedUserPrincipal principal) {
        return ResponseEntity.ok(authService.currentUser(principal.userId()));
    }

    @GetMapping("/api/auth/me")
    public ResponseEntity<UserProfileResponse> currentUser(@AuthenticationPrincipal AuthenticatedUserPrincipal principal) {
        return ResponseEntity.ok(authService.currentUser(principal.userId()));
    }
}
