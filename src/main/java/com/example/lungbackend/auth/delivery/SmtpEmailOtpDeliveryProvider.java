package com.example.lungbackend.auth.delivery;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import com.example.lungbackend.auth.config.AuthProperties;
import com.example.lungbackend.auth.model.OtpChannel;
import com.example.lungbackend.common.error.ApiException;

import org.springframework.http.HttpStatus;

@Component
@ConditionalOnProperty(prefix = "app.auth.email", name = "enabled", havingValue = "true")
public class SmtpEmailOtpDeliveryProvider implements OtpDeliveryProvider {

    private static final DateTimeFormatter EXPIRY_FORMATTER = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm 'UTC'");

    private final JavaMailSender mailSender;
    private final AuthProperties authProperties;

    public SmtpEmailOtpDeliveryProvider(JavaMailSender mailSender, AuthProperties authProperties) {
        this.mailSender = mailSender;
        this.authProperties = authProperties;
    }

    @Override
    public OtpChannel supportedChannel() {
        return OtpChannel.EMAIL;
    }

    @Override
    public void send(OtpDispatchRequest request) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(authProperties.getEmail().getFromAddress());
        message.setTo(request.destination());
        message.setSubject(authProperties.getEmail().getSubject());
        message.setText(buildBody(request));

        try {
            mailSender.send(message);
        } catch (MailException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Unable to deliver OTP email at this time.");
        }
    }

    private String buildBody(OtpDispatchRequest request) {
        return """
                Your Lung AI Assistant verification code is %s.

                This code expires at %s.
                If you did not request this code, please ignore this message.
                """
                .formatted(
                        request.otp(),
                        EXPIRY_FORMATTER.format(request.expiresAt().atOffset(ZoneOffset.UTC))
                );
    }
}
