package com.example.lungbackend.auth.service;

import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.example.lungbackend.auth.config.AuthProperties;
import com.example.lungbackend.auth.model.IdentifierType;
import com.example.lungbackend.auth.model.OtpChannel;
import com.example.lungbackend.common.error.ApiException;
import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.Phonenumber;

@Component
public class IdentifierNormalizer {

    private final PhoneNumberUtil phoneNumberUtil = PhoneNumberUtil.getInstance();
    private final AuthProperties authProperties;

    public IdentifierNormalizer(AuthProperties authProperties) {
        this.authProperties = authProperties;
    }

    public IdentifierDetails normalize(OtpChannel channel, String email, String phone) {
        return switch (channel) {
            case EMAIL -> normalizeEmail(email);
            case PHONE -> normalizePhone(phone);
        };
    }

    private IdentifierDetails normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "email is required for email-based OTP login.");
        }

        String normalized = email.trim().toLowerCase(Locale.ROOT);
        return new IdentifierDetails(normalized, maskEmail(normalized), IdentifierType.EMAIL, OtpChannel.EMAIL);
    }

    private IdentifierDetails normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "phone is required for phone-based OTP login.");
        }

        try {
            Phonenumber.PhoneNumber parsed = phoneNumberUtil.parse(phone, authProperties.getPhone().getDefaultRegion());
            if (!phoneNumberUtil.isValidNumber(parsed)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "phone must be a valid mobile number.");
            }

            String normalized = phoneNumberUtil.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164);
            return new IdentifierDetails(normalized, maskPhone(normalized), IdentifierType.PHONE, OtpChannel.PHONE);
        } catch (NumberParseException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "phone must be a valid mobile number.");
        }
    }

    private String maskEmail(String email) {
        String[] parts = email.split("@", 2);
        if (parts.length != 2) {
            return email;
        }

        String local = parts[0];
        String domain = parts[1];
        String visibleLocal = local.length() <= 2 ? local.substring(0, 1) : local.substring(0, 2);
        return visibleLocal + "***@" + domain;
    }

    private String maskPhone(String phone) {
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.length() <= 4) {
            return "****";
        }

        return "***" + digits.substring(digits.length() - 4);
    }
}
