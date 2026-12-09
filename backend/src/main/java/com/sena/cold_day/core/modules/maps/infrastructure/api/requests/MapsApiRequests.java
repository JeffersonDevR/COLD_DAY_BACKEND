package com.sena.cold_day.core.modules.maps.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Payloads del controller Maps. La validación Bean produce el 400 determinístico. */
public final class MapsApiRequests {

    private MapsApiRequests() {
    }

    public record GeocodeApiRequest(@JsonAlias("direccion") @NotBlank String address) {

        public GeocodeApiRequest {
            address = TextoPlano.limpiar(address);
        }
    }

    public record DistanciaApiRequest(
            @JsonAlias("origenLat") @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double originLat,
            @JsonAlias("origenLng") @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double originLng,
            @JsonAlias("destinoLat") @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double destinationLat,
            @JsonAlias("destinoLng") @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double destinationLng) {
    }

    /** Un extremo de la ruta; los rangos coinciden con {@code Point}. */
    public record PuntoApiRequest(
            @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double lat,
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double lng) {
    }

    /**
     * Payload de {@code POST /api/v1/maps/ruta}: {@code {origen:{lat,lng},
     * destino:{lat,lng}}}. Se valida igual que el resto de endpoints de puntos,
     * y {@code @Valid} en los componentes propaga la validación a los extremos.
     */
    public record RutaApiRequest(@JsonAlias("origen") @NotNull @Valid PuntoApiRequest origin,
            @JsonAlias("destino") @NotNull @Valid PuntoApiRequest destination) {
    }
}
