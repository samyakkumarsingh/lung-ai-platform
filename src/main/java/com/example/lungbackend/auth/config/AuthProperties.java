package com.example.lungbackend.auth.config;

import java.time.Duration;
import java.util.Base64;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import io.jsonwebtoken.io.DecodingException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Validated
@ConfigurationProperties(prefix = "app.auth")
public class AuthProperties {

    private List<String> allowedOrigins = new ArrayList<>();
    @Valid
    private final Jwt jwt = new Jwt();
    @Valid
    private final Otp otp = new Otp();
    @Valid
    private final Email email = new Email();
    @Valid
    private final Phone phone = new Phone();
    @Valid
    private final Sms sms = new Sms();

    public List<String> getAllowedOrigins() {
        return allowedOrigins;
    }

    public void setAllowedOrigins(List<String> allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    public Jwt getJwt() {
        return jwt;
    }

    public Otp getOtp() {
        return otp;
    }

    public Email getEmail() {
        return email;
    }

    public Phone getPhone() {
        return phone;
    }

    public Sms getSms() {
        return sms;
    }

    public static class Jwt {
        private String issuer;
        private Duration accessTokenTtl = Duration.ofHours(12);
        @NotBlank(message = "app.auth.jwt.secret must be configured. Set app.auth.jwt.secret or APP_AUTH_JWT_SECRET.")
        private String secret;

        public String getIssuer() {
            return issuer;
        }

        public void setIssuer(String issuer) {
            this.issuer = issuer;
        }

        public Duration getAccessTokenTtl() {
            return accessTokenTtl;
        }

        public void setAccessTokenTtl(Duration accessTokenTtl) {
            this.accessTokenTtl = accessTokenTtl;
        }

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        @AssertTrue(message = "app.auth.jwt.secret must be a Base64-encoded key of at least 32 bytes.")
        public boolean isSecretValid() {
            if (secret == null || secret.isBlank()) {
                return false;
            }

            try {
                return Base64.getDecoder().decode(secret).length >= 32;
            } catch (IllegalArgumentException | DecodingException exception) {
                return false;
            }
        }
    }

    public static class Otp {
        private int length = 6;
        private Duration ttl = Duration.ofMinutes(5);
        private Duration minRequestInterval = Duration.ofMinutes(1);
        private Duration requestWindow = Duration.ofMinutes(15);
        private int maxRequestsPerWindow = 5;
        private int maxVerificationAttempts = 5;
        @NotBlank(message = "app.auth.otp.hash-secret must be configured. Set app.auth.otp.hash-secret or APP_AUTH_OTP_HASH_SECRET.")
        @Size(min = 32, message = "app.auth.otp.hash-secret must contain at least 32 characters.")
        private String hashSecret;

        public int getLength() {
            return length;
        }

        public void setLength(int length) {
            this.length = length;
        }

        public Duration getTtl() {
            return ttl;
        }

        public void setTtl(Duration ttl) {
            this.ttl = ttl;
        }

        public Duration getMinRequestInterval() {
            return minRequestInterval;
        }

        public void setMinRequestInterval(Duration minRequestInterval) {
            this.minRequestInterval = minRequestInterval;
        }

        public Duration getRequestWindow() {
            return requestWindow;
        }

        public void setRequestWindow(Duration requestWindow) {
            this.requestWindow = requestWindow;
        }

        public int getMaxRequestsPerWindow() {
            return maxRequestsPerWindow;
        }

        public void setMaxRequestsPerWindow(int maxRequestsPerWindow) {
            this.maxRequestsPerWindow = maxRequestsPerWindow;
        }

        public int getMaxVerificationAttempts() {
            return maxVerificationAttempts;
        }

        public void setMaxVerificationAttempts(int maxVerificationAttempts) {
            this.maxVerificationAttempts = maxVerificationAttempts;
        }

        public String getHashSecret() {
            return hashSecret;
        }

        public void setHashSecret(String hashSecret) {
            this.hashSecret = hashSecret;
        }
    }

    public static class Email {
        private boolean enabled;
        private String fromAddress;
        private String subject;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getFromAddress() {
            return fromAddress;
        }

        public void setFromAddress(String fromAddress) {
            this.fromAddress = fromAddress;
        }

        public String getSubject() {
            return subject;
        }

        public void setSubject(String subject) {
            this.subject = subject;
        }
    }

    public static class Phone {
        private String defaultRegion = "US";

        public String getDefaultRegion() {
            return defaultRegion;
        }

        public void setDefaultRegion(String defaultRegion) {
            this.defaultRegion = defaultRegion;
        }
    }

    public static class Sms {
        private String provider = "none";
        private final Twilio twilio = new Twilio();

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public Twilio getTwilio() {
            return twilio;
        }
    }

    public static class Twilio {
        private String accountSid;
        private String authToken;
        private String fromNumber;

        public String getAccountSid() {
            return accountSid;
        }

        public void setAccountSid(String accountSid) {
            this.accountSid = accountSid;
        }

        public String getAuthToken() {
            return authToken;
        }

        public void setAuthToken(String authToken) {
            this.authToken = authToken;
        }

        public String getFromNumber() {
            return fromNumber;
        }

        public void setFromNumber(String fromNumber) {
            this.fromNumber = fromNumber;
        }
    }
}
