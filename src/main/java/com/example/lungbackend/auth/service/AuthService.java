package com.example.lungbackend.auth.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.lungbackend.auth.config.AuthProperties;
import com.example.lungbackend.auth.delivery.OtpDeliveryRouter;
import com.example.lungbackend.auth.delivery.OtpDispatchRequest;
import com.example.lungbackend.auth.dto.AuthTokenResponse;
import com.example.lungbackend.auth.dto.RequestOtpRequest;
import com.example.lungbackend.auth.dto.RequestOtpResponse;
import com.example.lungbackend.auth.dto.UserProfileResponse;
import com.example.lungbackend.auth.dto.VerifyOtpRequest;
import com.example.lungbackend.auth.entity.OtpVerification;
import com.example.lungbackend.auth.entity.User;
import com.example.lungbackend.auth.model.IdentifierType;
import com.example.lungbackend.auth.model.UserRole;
import com.example.lungbackend.auth.repository.OtpVerificationRepository;
import com.example.lungbackend.auth.repository.UserRepository;
import com.example.lungbackend.common.error.ApiException;
import com.example.lungbackend.security.JwtTokenService;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final OtpVerificationRepository otpVerificationRepository;
    private final IdentifierNormalizer identifierNormalizer;
    private final OtpCodeGenerator otpCodeGenerator;
    private final OtpHashingService otpHashingService;
    private final OtpDeliveryRouter otpDeliveryRouter;
    private final JwtTokenService jwtTokenService;
    private final AuthProperties authProperties;
    private final Clock clock;

    public AuthService(
            UserRepository userRepository,
            OtpVerificationRepository otpVerificationRepository,
            IdentifierNormalizer identifierNormalizer,
            OtpCodeGenerator otpCodeGenerator,
            OtpHashingService otpHashingService,
            OtpDeliveryRouter otpDeliveryRouter,
            JwtTokenService jwtTokenService,
            AuthProperties authProperties,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.otpVerificationRepository = otpVerificationRepository;
        this.identifierNormalizer = identifierNormalizer;
        this.otpCodeGenerator = otpCodeGenerator;
        this.otpHashingService = otpHashingService;
        this.otpDeliveryRouter = otpDeliveryRouter;
        this.jwtTokenService = jwtTokenService;
        this.authProperties = authProperties;
        this.clock = clock;
    }

    @Transactional
    public RequestOtpResponse requestOtp(RequestOtpRequest request) {
        IdentifierDetails identifier = identifierNormalizer.normalize(request.channel(), request.email(), request.phone());
        Optional<User> existingUser = findUserByIdentifier(identifier);
        validateRegistrationFields(existingUser.isPresent(), request.name(), request.role());
        enforceRequestRateLimits(identifier.normalizedValue());

        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(authProperties.getOtp().getTtl());
        String challengeId = UUID.randomUUID().toString();
        String otp = otpCodeGenerator.generate(authProperties.getOtp().getLength());

        OtpVerification challenge = new OtpVerification();
        challenge.setId(challengeId);
        challenge.setIdentifier(identifier.normalizedValue());
        challenge.setIdentifierType(identifier.type());
        challenge.setDeliveryChannel(identifier.channel());
        challenge.setOtpHash(otpHashingService.hash(challengeId, identifier.normalizedValue(), otp));
        challenge.setExpiresAt(expiresAt);
        challenge.setVerified(false);
        challenge.setFailedAttempts(0);
        challenge.setRequestedName(trimToNull(request.name()));
        challenge.setRequestedRole(request.role());

        otpDeliveryRouter.send(new OtpDispatchRequest(
                identifier.channel(),
                identifier.normalizedValue(),
                identifier.maskedValue(),
                otp,
                expiresAt
        ));

        otpVerificationRepository.save(challenge);

        return new RequestOtpResponse(
                challenge.getId(),
                identifier.maskedValue(),
                expiresAt,
                now.plus(authProperties.getOtp().getMinRequestInterval()),
                existingUser.isPresent()
        );
    }

    @Transactional
    public AuthTokenResponse verifyOtp(VerifyOtpRequest request) {
        IdentifierDetails identifier = identifierNormalizer.normalize(request.channel(), request.email(), request.phone());
        if (request.otp().length() != authProperties.getOtp().getLength()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "OTP must be exactly " + authProperties.getOtp().getLength() + " digits long."
            );
        }
        OtpVerification challenge = otpVerificationRepository.findById(request.challengeId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid or expired OTP."));

        validateChallenge(challenge, identifier);
        Instant now = Instant.now(clock);

        if (challenge.getConsumedAt() != null || challenge.isVerified()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid or expired OTP.");
        }

        if (challenge.getExpiresAt().isBefore(now)) {
            challenge.setConsumedAt(now);
            otpVerificationRepository.save(challenge);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid or expired OTP.");
        }

        if (challenge.getFailedAttempts() >= authProperties.getOtp().getMaxVerificationAttempts()) {
            challenge.setConsumedAt(now);
            otpVerificationRepository.save(challenge);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "OTP verification limit exceeded. Request a new code.");
        }

        if (!otpHashingService.matches(challenge.getId(), identifier.normalizedValue(), request.otp(), challenge.getOtpHash())) {
            challenge.setFailedAttempts(challenge.getFailedAttempts() + 1);
            if (challenge.getFailedAttempts() >= authProperties.getOtp().getMaxVerificationAttempts()) {
                challenge.setConsumedAt(now);
            }
            otpVerificationRepository.save(challenge);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid or expired OTP.");
        }

        User user = findUserByIdentifier(identifier)
                .orElseGet(() -> createUserFromChallenge(challenge, identifier));

        updateUserVerificationState(user, identifier.type(), now);
        user.setLastLoginAt(now);
        userRepository.save(user);

        challenge.setVerified(true);
        challenge.setVerifiedAt(now);
        challenge.setConsumedAt(now);
        otpVerificationRepository.save(challenge);

        JwtTokenService.TokenDetails tokenDetails = jwtTokenService.generateToken(user, now);
        return new AuthTokenResponse(
                tokenDetails.token(),
                "Bearer",
                tokenDetails.expiresAt(),
                mapUser(user)
        );
    }

    @Transactional(readOnly = true)
    public UserProfileResponse currentUser(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found."));
        return mapUser(user);
    }

    private void validateRegistrationFields(boolean existingUser, String name, UserRole role) {
        if (existingUser) {
            return;
        }

        if (trimToNull(name) == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "name is required when registering a new account.");
        }

        if (role == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "role is required when registering a new account.");
        }
    }

    private void enforceRequestRateLimits(String identifier) {
        Instant now = Instant.now(clock);
        long requestsInWindow = otpVerificationRepository.countByIdentifierAndCreatedAtAfter(
                identifier,
                now.minus(authProperties.getOtp().getRequestWindow())
        );

        if (requestsInWindow >= authProperties.getOtp().getMaxRequestsPerWindow()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many OTP requests. Please try again later.");
        }

        OtpVerification latestChallenge = otpVerificationRepository.findTopByIdentifierOrderByCreatedAtDesc(identifier);
        if (latestChallenge != null && latestChallenge.getCreatedAt() != null) {
            Instant nextAllowedAt = latestChallenge.getCreatedAt().plus(authProperties.getOtp().getMinRequestInterval());
            if (nextAllowedAt.isAfter(now)) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Please wait before requesting another OTP.");
            }
        }
    }

    private Optional<User> findUserByIdentifier(IdentifierDetails identifier) {
        return switch (identifier.type()) {
            case EMAIL -> userRepository.findByEmailIgnoreCase(identifier.normalizedValue());
            case PHONE -> userRepository.findByPhone(identifier.normalizedValue());
        };
    }

    private void validateChallenge(OtpVerification challenge, IdentifierDetails identifier) {
        if (!challenge.getIdentifier().equals(identifier.normalizedValue())
                || challenge.getIdentifierType() != identifier.type()
                || challenge.getDeliveryChannel() != identifier.channel()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid or expired OTP.");
        }
    }

    private User createUserFromChallenge(OtpVerification challenge, IdentifierDetails identifier) {
        String requestedName = trimToNull(challenge.getRequestedName());
        if (requestedName == null || challenge.getRequestedRole() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "Registration details are missing for this OTP challenge.");
        }

        User user = new User();
        user.setName(requestedName);
        user.setRole(challenge.getRequestedRole());
        if (identifier.type() == IdentifierType.EMAIL) {
            user.setEmail(identifier.normalizedValue());
        } else {
            user.setPhone(identifier.normalizedValue());
        }
        return user;
    }

    private void updateUserVerificationState(User user, IdentifierType identifierType, Instant now) {
        if (identifierType == IdentifierType.EMAIL) {
            user.setEmailVerifiedAt(now);
        } else {
            user.setPhoneVerifiedAt(now);
        }
    }

    private UserProfileResponse mapUser(User user) {
        return new UserProfileResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole()
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
