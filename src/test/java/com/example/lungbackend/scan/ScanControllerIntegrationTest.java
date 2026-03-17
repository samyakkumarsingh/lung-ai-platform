package com.example.lungbackend.scan;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.example.lungbackend.auth.JsonTestUtils;
import com.example.lungbackend.auth.delivery.OtpDeliveryProvider;
import com.example.lungbackend.auth.delivery.OtpDispatchRequest;
import com.example.lungbackend.auth.entity.User;
import com.example.lungbackend.auth.model.OtpChannel;
import com.example.lungbackend.auth.repository.UserRepository;
import com.example.lungbackend.auth.service.OtpCodeGenerator;
import com.example.lungbackend.scan.entity.ScanRecord;
import com.example.lungbackend.scan.repository.ScanRecordRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ScanControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ScanRecordRepository scanRecordRepository;

    @Test
    void patientShouldReceiveOwnScanHistoryOrderedByLatestFirst() throws Exception {
        String challengeResponse = mockMvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "channel": "EMAIL",
                                  "email": "history@example.com",
                                  "name": "History Patient",
                                  "role": "PATIENT"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String challengeId = JsonTestUtils.readJsonPath(challengeResponse, "$.challengeId");

        String verifyResponse = mockMvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "challengeId": "%s",
                                  "channel": "EMAIL",
                                  "email": "history@example.com",
                                  "otp": "123456"
                                }
                                """.formatted(challengeId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String accessToken = JsonTestUtils.readJsonPath(verifyResponse, "$.accessToken");
        User user = userRepository.findByEmailIgnoreCase("history@example.com").orElseThrow();

        ScanRecord olderScan = new ScanRecord();
        olderScan.setUser(user);
        olderScan.setFilename("older-scan.png");
        olderScan.setResultJson("{\"detections\":[]}");
        scanRecordRepository.save(olderScan);

        Thread.sleep(10L);

        ScanRecord latestScan = new ScanRecord();
        latestScan.setUser(user);
        latestScan.setFilename("latest-scan.png");
        latestScan.setResultJson("{\"detections\":[{\"class\":\"nodule\",\"confidence\":0.91}]}");
        scanRecordRepository.save(latestScan);

        mockMvc.perform(get("/api/scans")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].filename").value("latest-scan.png"))
                .andExpect(jsonPath("$[1].filename").value("older-scan.png"));
    }

    @TestConfiguration
    static class TestConfig {

        @Bean
        @Primary
        OtpCodeGenerator fixedOtpCodeGenerator() {
            return length -> "123456";
        }

        @Bean
        OtpDeliveryProvider testEmailOtpDeliveryProvider() {
            return new OtpDeliveryProvider() {
                @Override
                public OtpChannel supportedChannel() {
                    return OtpChannel.EMAIL;
                }

                @Override
                public void send(OtpDispatchRequest request) {
                    // Intentionally no-op in tests.
                }
            };
        }
    }
}
