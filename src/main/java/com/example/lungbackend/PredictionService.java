package com.example.lungbackend;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.example.lungbackend.auth.entity.User;
import com.example.lungbackend.auth.repository.UserRepository;
import com.example.lungbackend.common.error.ApiException;
import com.example.lungbackend.prediction.dto.PredictionResponse;
import com.example.lungbackend.scan.entity.ScanRecord;
import com.example.lungbackend.scan.repository.ScanRecordRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class PredictionService {

    private static final Logger log = LoggerFactory.getLogger(PredictionService.class);

    private final UserRepository userRepository;
    private final ScanRecordRepository scanRecordRepository;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;

    @Value("${ai-engine.base-url:http://127.0.0.1:8000}")
    private String aiEngineBaseUrl;

    public PredictionService(
            UserRepository userRepository,
            ScanRecordRepository scanRecordRepository,
            ObjectMapper objectMapper,
            RestTemplateBuilder restTemplateBuilder
    ) {
        this.userRepository = userRepository;
        this.scanRecordRepository = scanRecordRepository;
        this.objectMapper = objectMapper;
        this.restTemplate = restTemplateBuilder
                .setConnectTimeout(Duration.ofSeconds(10))
                .setReadTimeout(Duration.ofSeconds(120))
                .build();
    }

    /**
     * Runs AI prediction. When userId is null (dev bypass), the scan is
     * not persisted to the database but the prediction is still returned.
     */
    @Transactional
    public PredictionResponse callAI(String userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "File is required.");
        }

        String filename = resolveFilename(file);
        String url = aiEngineBaseUrl + "/predict";
        byte[] fileBytes = readFileBytes(file);

        HttpEntity<MultiValueMap<String, Object>> request = buildPredictionRequest(file, filename, fileBytes);
        log.info("Submitting scan '{}' for AI analysis to {}", filename, url);

        try {
            ResponseEntity<String> response = restTemplate.postForEntity(url, request, String.class);
            PredictionResponse prediction = parsePrediction(response.getBody(), filename);

            if (userId != null && !userId.isBlank()) {
                persistPrediction(userId, prediction);
                log.info("Prediction saved for user '{}' and file '{}'", userId, filename);
            } else {
                log.info("Dev/anonymous prediction for '{}' — skipping persistence", filename);
            }

            return prediction;
        } catch (RestClientResponseException exception) {
            log.error("AI engine returned {} for '{}': {}",
                    exception.getStatusCode().value(), filename,
                    exception.getResponseBodyAsString(), exception);
            throw new ApiException(HttpStatus.BAD_GATEWAY, buildAiErrorMessage(exception));
        } catch (ResourceAccessException exception) {
            log.error("AI engine is unreachable for '{}'", filename, exception);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI engine is unavailable. Please try again.");
        }
    }

    private byte[] readFileBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Failed to read uploaded file.");
        }
    }

    private HttpEntity<MultiValueMap<String, Object>> buildPredictionRequest(MultipartFile file, String filename, byte[] fileBytes) {
        ByteArrayResource resource = new ByteArrayResource(fileBytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        };

        HttpHeaders fileHeaders = new HttpHeaders();
        fileHeaders.setContentDispositionFormData("file", filename);
        fileHeaders.setContentType(resolveFileContentType(file.getContentType()));

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new HttpEntity<>(resource, fileHeaders));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return new HttpEntity<>(body, headers);
    }

    private PredictionResponse parsePrediction(String raw, String fallbackFilename) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Empty AI response.");
        }

        try {
            JsonNode root = objectMapper.readTree(raw);
            if (!root.isObject()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "AI response must be a JSON object.");
            }

            PredictionResponse response = objectMapper.treeToValue(root, PredictionResponse.class);
            validatePredictionResponse(response);

            return new PredictionResponse(
                    isBlank(response.filename()) ? fallbackFilename : response.filename(),
                    isBlank(response.prediction()) ? "NO_FINDING" : response.prediction(),
                    normalizeConfidence(response.confidence()),
                    resolveHeatmap(response.heatmap()),
                    response.detections() == null ? List.of() : response.detections()
            );
        } catch (JsonProcessingException exception) {
            log.error("Failed to parse AI response JSON: {}", raw, exception);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Invalid AI JSON response.");
        }
    }

    private void validatePredictionResponse(PredictionResponse response) {
        if (response == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI response payload is missing.");
        }
        if (response.confidence() != null && !Double.isFinite(response.confidence())) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI confidence value is invalid.");
        }
    }

    private void persistPrediction(String userId, PredictionResponse prediction) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Authenticated user was not found."));

        ScanRecord record = new ScanRecord();
        record.setUser(user);
        record.setFilename(prediction.filename());
        record.setResultJson(toJson(prediction));
        record.setPredictionLabel(prediction.prediction());
        record.setConfidenceScore(toDatabaseConfidence(prediction.confidence()));
        record.setHeatmapReference(prediction.heatmap());
        scanRecordRepository.save(record);
    }

    private Double normalizeConfidence(Double confidence) {
        if (confidence == null) {
            return 0.0d;
        }
        if (!Double.isFinite(confidence)) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI confidence value is invalid.");
        }

        double value = confidence;
        if (value < 0.0d) {
            value = 0.0d;
        }
        if (value > 1.0d) {
            value = 1.0d;
        }

        return BigDecimal.valueOf(value)
                .setScale(5, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private BigDecimal toDatabaseConfidence(Double confidence) {
        return BigDecimal.valueOf(normalizeConfidence(confidence))
                .setScale(5, RoundingMode.HALF_UP);
    }

    private String toJson(PredictionResponse prediction) {
        try {
            return objectMapper.writeValueAsString(prediction);
        } catch (JsonProcessingException exception) {
            log.error("Failed to serialize prediction response for '{}'", prediction.filename(), exception);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "JSON serialization failed.");
        }
    }

    private String resolveFilename(MultipartFile file) {
        String originalFilename = file.getOriginalFilename();
        return isBlank(originalFilename) ? "scan.jpg" : originalFilename;
    }

    private String resolveHeatmap(String heatmap) {
        if (isBlank(heatmap)) {
            return null;
        }
        if (heatmap.startsWith("http://") || heatmap.startsWith("https://") || heatmap.startsWith("data:")) {
            return heatmap;
        }
        return aiEngineBaseUrl + (heatmap.startsWith("/") ? heatmap : "/" + heatmap);
    }

    private MediaType resolveFileContentType(String contentType) {
        if (isBlank(contentType)) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }

        try {
            return MediaType.parseMediaType(contentType);
        } catch (Exception exception) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    private String buildAiErrorMessage(RestClientResponseException exception) {
        String responseBody = exception.getResponseBodyAsString();
        if (responseBody == null || responseBody.isBlank()) {
            return "AI engine returned an error response.";
        }

        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode detail = root.get("detail");
            if (detail != null && detail.isTextual() && !detail.asText().isBlank()) {
                return "AI engine error: " + detail.asText();
            }
        } catch (JsonProcessingException ignored) {
            // Fall through to a safe string summary.
        }

        return "AI engine error: " + responseBody;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
