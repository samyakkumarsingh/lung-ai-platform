package com.example.lungbackend.auth.delivery;

import com.example.lungbackend.auth.model.OtpChannel;

public interface OtpDeliveryProvider {

    OtpChannel supportedChannel();

    void send(OtpDispatchRequest request);
}
