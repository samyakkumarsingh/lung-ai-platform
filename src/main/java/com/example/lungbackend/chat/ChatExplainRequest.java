package com.example.lungbackend.chat;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ChatExplainRequest(
        String question,
        String prediction,
        Double confidence,
        List<DetectionSummary> detections
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DetectionSummary(
            String className,
            Double confidence,
            List<Double> bbox
    ) {
    }
}
