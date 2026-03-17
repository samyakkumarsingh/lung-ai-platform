package com.example.lungbackend.auth.delivery;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.example.lungbackend.auth.config.AuthProperties;
import com.example.lungbackend.auth.model.OtpChannel;
import com.example.lungbackend.common.error.ApiException;

@Component
@ConditionalOnProperty(prefix = "app.auth.sms", name = "provider", havingValue = "twilio")
public class TwilioSmsOtpDeliveryProvider implements OtpDeliveryProvider {

    private final RestClient restClient;
    private final AuthProperties authProperties;

    public TwilioSmsOtpDeliveryProvider(RestClient.Builder restClientBuilder, AuthProperties authProperties) {
        this.authProperties = authProperties;
        validateConfiguration();
        this.restClient = restClientBuilder
                .baseUrl("https://api.twilio.com/2010-04-01/Accounts/" + authProperties.getSms().getTwilio().getAccountSid())
                .defaultHeaders(headers -> headers.setBasicAuth(
                        authProperties.getSms().getTwilio().getAccountSid(),
                        authProperties.getSms().getTwilio().getAuthToken()
                ))
                .build();
    }

    @Override
    public OtpChannel supportedChannel() {
        return OtpChannel.PHONE;
    }

    @Override
    public void send(OtpDispatchRequest request) {
        MultiValueMap<String, String> payload = new LinkedMultiValueMap<>();
        payload.add("To", request.destination());
        payload.add("From", authProperties.getSms().getTwilio().getFromNumber());
        payload.add(
                "Body",
                "Your Lung AI Assistant verification code is "
                        + request.otp()
                        + ". It expires at "
                        + request.expiresAt()
                        + " UTC."
        );

        try {
            restClient.post()
                    .uri("/Messages.json")
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_FORM_URLENCODED_VALUE)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Unable to deliver OTP SMS at this time.");
        }
    }

    private void validateConfiguration() {
        AuthProperties.Twilio twilio = authProperties.getSms().getTwilio();
        if (isBlank(twilio.getAccountSid()) || isBlank(twilio.getAuthToken()) || isBlank(twilio.getFromNumber())) {
            throw new IllegalStateException("Twilio SMS delivery is enabled but required properties are missing.");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
