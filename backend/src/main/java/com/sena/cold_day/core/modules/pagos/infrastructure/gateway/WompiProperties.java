package com.sena.cold_day.core.modules.pagos.infrastructure.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.pagos.wompi")
public record WompiProperties(
        String publicKey,
        String privateKey,
        String integritySecret,
        String eventsSecret,
        String checkoutUrl,
        String apiUrl) {

    public WompiProperties {
        checkoutUrl = (checkoutUrl == null || checkoutUrl.isBlank())
                ? "https://checkout.wompi.co/p/"
                : checkoutUrl.trim();
        apiUrl = (apiUrl == null || apiUrl.isBlank())
                ? "https://sandbox.wompi.co/v1"
                : apiUrl.trim();
    }
}
