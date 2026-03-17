package com.example.lungbackend.chat;

public record ChatExplainResponse(
        String answer,
        String prediction,
        String riskLevel,
        int detectionCount
) {
}
