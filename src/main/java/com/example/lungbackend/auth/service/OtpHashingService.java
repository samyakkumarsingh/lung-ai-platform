package com.example.lungbackend.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.example.lungbackend.auth.config.AuthProperties;

@Component
public class OtpHashingService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final SecretKeySpec secretKeySpec;

    public OtpHashingService(AuthProperties authProperties) {
        String secret = authProperties.getOtp().getHashSecret();
        if (secret == null || secret.isBlank() || secret.length() < 32) {
            throw new IllegalStateException(
                    "OTP hashing secret is invalid. Configure app.auth.otp.hash-secret or APP_AUTH_OTP_HASH_SECRET with at least 32 characters."
            );
        }
        this.secretKeySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM);
    }

    public String hash(String challengeId, String identifier, String otp) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(secretKeySpec);
            byte[] digest = mac.doFinal((challengeId + ":" + identifier + ":" + otp).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to hash OTP challenge.", exception);
        }
    }

    public boolean matches(String challengeId, String identifier, String rawOtp, String expectedHash) {
        byte[] provided = hash(challengeId, identifier, rawOtp).getBytes(StandardCharsets.UTF_8);
        byte[] expected = expectedHash.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(provided, expected);
    }
}
