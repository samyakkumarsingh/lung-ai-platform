package com.example.lungbackend.auth.service;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

@Component
public class SecureOtpCodeGenerator implements OtpCodeGenerator {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Override
    public String generate(int length) {
        StringBuilder builder = new StringBuilder(length);
        for (int index = 0; index < length; index++) {
            builder.append(SECURE_RANDOM.nextInt(10));
        }
        return builder.toString();
    }
}
