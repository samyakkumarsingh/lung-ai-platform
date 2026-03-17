package com.example.lungbackend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import com.example.lungbackend.auth.entity.User;
import com.example.lungbackend.auth.model.UserRole;
import com.example.lungbackend.auth.repository.UserRepository;
import com.example.lungbackend.common.error.ApiException;
import com.example.lungbackend.prediction.dto.PredictionResponse;
import com.example.lungbackend.scan.entity.ScanRecord;
import com.example.lungbackend.scan.repository.ScanRecordRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class PredictionServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private ScanRecordRepository scanRecordRepository;

    @Mock
    private RestTemplateBuilder restTemplateBuilder;

    @Mock
    private RestTemplate restTemplate;

    private PredictionService predictionService;

    @BeforeEach
    void setUp() {
        predictionService = new PredictionService(
                userRepository,
                scanRecordRepository,
                new ObjectMapper(),
                restTemplateBuilder
        );
        ReflectionTestUtils.setField(predictionService, "aiEngineBaseUrl", "http://127.0.0.1:8000");
        when(restTemplateBuilder.setConnectTimeout(any())).thenReturn(restTemplateBuilder);
        when(restTemplateBuilder.setReadTimeout(any())).thenReturn(restTemplateBuilder);
        when(restTemplateBuilder.build()).thenReturn(restTemplate);
        when(scanRecordRepository.save(any(ScanRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void shouldStorePredictionResultForAuthenticatedUser() {
        User user = new User();
        user.setId("user-123");
        user.setName("Dr. House");
        user.setRole(UserRole.DOCTOR);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "scan.png",
                "image/png",
                "fake-image".getBytes(StandardCharsets.UTF_8)
        );

        when(userRepository.findById("user-123")).thenReturn(Optional.of(user));
        when(restTemplate.postForEntity(
                eq("http://127.0.0.1:8000/predict"),
                any(HttpEntity.class),
                eq(String.class)
        )).thenReturn(ResponseEntity.ok("""
                {
                  "filename":"scan.png",
                  "prediction":"nodule",
                  "confidence":0.91,
                  "heatmap":"/results/scan_heatmap.jpg",
                  "detections":[]
                }
                """));

        PredictionResponse result = predictionService.callAI("user-123", file);

        ArgumentCaptor<ScanRecord> captor = ArgumentCaptor.forClass(ScanRecord.class);
        verify(scanRecordRepository).save(captor.capture());

        ScanRecord saved = captor.getValue();
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.getFilename()).isEqualTo("scan.png");
        assertThat(saved.getPredictionLabel()).isEqualTo("nodule");
        assertThat(saved.getConfidenceScore()).isEqualByComparingTo(new BigDecimal("0.91000"));
        assertThat(saved.getHeatmapReference()).isEqualTo("http://127.0.0.1:8000/results/scan_heatmap.jpg");
        assertThat(saved.getResultJson()).contains("\"prediction\":\"nodule\"");
        assertThat(result.prediction()).isEqualTo("nodule");
        assertThat(result.confidence()).isEqualTo(0.91d);
        assertThat(result.heatmap()).isEqualTo("http://127.0.0.1:8000/results/scan_heatmap.jpg");
    }

    @Test
    void shouldReturnMeaningfulErrorWhenAiReturnsInvalidJson() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "scan.png",
                "image/png",
                "fake-image".getBytes(StandardCharsets.UTF_8)
        );

        when(restTemplate.postForEntity(
                eq("http://127.0.0.1:8000/predict"),
                any(HttpEntity.class),
                eq(String.class)
        )).thenReturn(ResponseEntity.ok("{not-json"));

        assertThatThrownBy(() -> predictionService.callAI("user-123", file))
                .isInstanceOf(ApiException.class)
                .hasMessage("Invalid AI JSON response.");
    }

    @Test
    void shouldReturnMeaningfulErrorWhenAiReturnsErrorResponse() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "scan.png",
                "image/png",
                "fake-image".getBytes(StandardCharsets.UTF_8)
        );

        when(restTemplate.postForEntity(
                eq("http://127.0.0.1:8000/predict"),
                any(HttpEntity.class),
                eq(String.class)
        )).thenThrow(HttpServerErrorException.create(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Internal Server Error",
                HttpHeaders.EMPTY,
                "{\"detail\":\"Prediction failed in model\"}".getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8
        ));

        assertThatThrownBy(() -> predictionService.callAI("user-123", file))
                .isInstanceOf(ApiException.class)
                .hasMessage("AI engine error: Prediction failed in model");
    }
}
