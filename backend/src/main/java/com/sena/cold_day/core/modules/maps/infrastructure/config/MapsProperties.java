package com.sena.cold_day.core.modules.maps.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Mapbox credentials and proxy behaviour (prefix {@code app.maps}).
 * The real token lives in {@code backend/.env} ({@code MAPBOX_ACCESS_TOKEN}) or in
 * an environment variable; here there is only the mapping. Booting without a key
 * is allowed for quota-free development: the use cases raise
 * {@code MapsNoDisponibleException} and the controller answers 503 with an
 * actionable message.
 *
 * <p>{@code cacheTtlSegundos} and {@code cacheMaxEntradas} bound the in-memory
 * route cache ({@code RutaCache}), the only guard between the live map and the
 * billed Directions API. {@code geocodificacionPermanente} pide el modo permanente de
 * Mapbox Geocoding, que su licencia exige para guardar el resultado.
 */
@ConfigurationProperties(prefix = "app.maps")
public record MapsProperties(String apiKey, boolean enabled, String language, String region, int timeoutMs,
        int cacheTtlSegundos, int cacheMaxEntradas, boolean geocodificacionPermanente) {

    public MapsProperties {
        if (language == null || language.isBlank()) {
            language = "es";
        }
        if (region == null || region.isBlank()) {
            region = "CO";
        }
        if (timeoutMs <= 0) {
            timeoutMs = 4000;
        }
        if (cacheTtlSegundos <= 0) {
            cacheTtlSegundos = 60;
        }
        if (cacheMaxEntradas <= 0) {
            cacheMaxEntradas = 200;
        }
    }

    public boolean configured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public boolean usable() {
        return enabled && configured();
    }
}
