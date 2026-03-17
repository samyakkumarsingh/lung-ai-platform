package com.example.lungbackend.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;

import com.example.lungbackend.auth.delivery.OtpDeliveryProvider;
import com.example.lungbackend.auth.delivery.OtpDispatchRequest;
import com.example.lungbackend.auth.model.OtpChannel;
import com.example.lungbackend.auth.service.OtpCodeGenerator;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldIssueJwtForNewEmailUserAndReturnCurrentProfile() throws Exception {
        String requestResponse = mockMvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "channel": "EMAIL",
                                  "email": "doctor@example.com",
                                  "name": "Dr. Meredith Grey",
                                  "role": "DOCTOR"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.existingUser").value(false))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String challengeId = JsonTestUtils.readJsonPath(requestResponse, "$.challengeId");

        String verifyResponse = mockMvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "challengeId": "%s",
                                  "channel": "EMAIL",
                                  "email": "doctor@example.com",
                                  "otp": "123456"
                                }
                                """.formatted(challengeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.role").value("DOCTOR"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String accessToken = JsonTestUtils.readJsonPath(verifyResponse, "$.accessToken");

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("doctor@example.com"))
                .andExpect(jsonPath("$.role").value("DOCTOR"));
    }

    @Test
    void shouldRateLimitRapidOtpRequests() throws Exception {
        String body = """
                {
                  "channel": "EMAIL",
                  "email": "patient@example.com",
                  "name": "Patient Zero",
                  "role": "PATIENT"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isTooManyRequests());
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
