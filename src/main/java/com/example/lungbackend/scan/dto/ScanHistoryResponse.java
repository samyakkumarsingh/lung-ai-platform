package com.example.lungbackend.scan.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.databind.JsonNode;

public record ScanHistoryResponse(
        String id,
        String userId,
        String userName,
        String filename,
        String prediction,
        BigDecimal confidence,
        String heatmap,
        JsonNode result,
        Instant createdAt
) {
}
