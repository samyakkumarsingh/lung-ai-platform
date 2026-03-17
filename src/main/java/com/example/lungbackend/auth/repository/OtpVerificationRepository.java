package com.example.lungbackend.auth.repository;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.lungbackend.auth.entity.OtpVerification;

public interface OtpVerificationRepository extends JpaRepository<OtpVerification, String> {

    long countByIdentifierAndCreatedAtAfter(String identifier, Instant threshold);

    OtpVerification findTopByIdentifierOrderByCreatedAtDesc(String identifier);
}
