package com.example.lungbackend.security;

import java.time.Instant;
import java.util.Date;

import org.springframework.stereotype.Service;

import com.example.lungbackend.auth.config.AuthProperties;
import com.example.lungbackend.auth.entity.User;
import com.example.lungbackend.auth.model.UserRole;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import javax.crypto.SecretKey;

@Service
public class JwtTokenService {

    private final AuthProperties authProperties;
    private final SecretKey signingKey;

    public JwtTokenService(AuthProperties authProperties) {
        this.authProperties = authProperties;
        String secret = authProperties.getJwt().getSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT signing secret is missing. Configure app.auth.jwt.secret or APP_AUTH_JWT_SECRET before starting the application."
            );
        }

        byte[] keyBytes;
        try {
            keyBytes = Decoders.BASE64.decode(secret);
        } catch (RuntimeException exception) {
            throw new IllegalStateException(
                    "JWT signing secret is invalid. app.auth.jwt.secret must be Base64-encoded and at least 32 bytes after decoding.",
                    exception
            );
        }

        if (keyBytes.length < 32) {
            throw new IllegalStateException(
                    "JWT signing secret is too short. app.auth.jwt.secret must decode to at least 32 bytes."
            );
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public TokenDetails generateToken(User user, Instant issuedAt) {
        Instant expiresAt = issuedAt.plus(authProperties.getJwt().getAccessTokenTtl());

        String token = Jwts.builder()
                .issuer(authProperties.getJwt().getIssuer())
                .subject(user.getId())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey)
                .compact();

        return new TokenDetails(token, expiresAt);
    }

    public AuthenticatedUserPrincipal parseToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        UserRole role = UserRole.valueOf(claims.get("role", String.class));
        return new AuthenticatedUserPrincipal(claims.getSubject(), role);
    }

    public record TokenDetails(String token, Instant expiresAt) {
    }
}
