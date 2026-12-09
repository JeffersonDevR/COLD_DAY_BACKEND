package com.sena.cold_day.core.modules.geolocalizacion.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.Point;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * Coordinate payload for the location-capture endpoints. Bean validation
 * produces the deterministic 400 before {@link Point} is constructed; the
 * value object still enforces the same range at the domain boundary.
 */
public record UbicacionApiRequest(
        @JsonAlias("latitud") @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @JsonAlias("longitud") @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude) {

    public Point toPoint() {
        return new Point(latitude, longitude);
    }
}
