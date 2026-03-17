package com.example.lungbackend.prediction.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PredictionResponse(
        String filename,
        String prediction,
        Double confidence,
        String heatmap,
        List<PredictionDetectionResponse> detections
) {
}
