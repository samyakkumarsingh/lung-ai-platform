package com.example.lungbackend.auth.delivery;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.example.lungbackend.auth.model.OtpChannel;
import com.example.lungbackend.common.error.ApiException;

@Component
public class OtpDeliveryRouter {

    private final Map<OtpChannel, OtpDeliveryProvider> providers = new EnumMap<>(OtpChannel.class);

    public OtpDeliveryRouter(List<OtpDeliveryProvider> providers) {
        providers.forEach(provider -> this.providers.put(provider.supportedChannel(), provider));
    }

    public void send(OtpDispatchRequest request) {
        OtpDeliveryProvider provider = providers.get(request.channel());
        if (provider == null) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    request.channel() + " OTP delivery is not configured on this server."
            );
        }
        provider.send(request);
    }
}
