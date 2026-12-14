package com.sena.cold_day.core.modules.ot.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import java.util.List;

import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.CategoriaServicio;
import com.sena.cold_day.core.shared.domain.Point;
import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * OT creation payload (RF-F1-08): category, fault description, evidence and
 * geocoded address. The cliente is derived from the authenticated principal,
 * never from the body.
 */
public record OtApiRequest(
        @JsonAlias("categoriaServicio") @NotNull CategoriaServicio serviceCategory,
        @JsonAlias("descripcionFalla") @NotBlank @Size(max = 1000) String faultDescription,
        @JsonAlias("evidenciaUrls") @Size(max = 10) List<@NotBlank @Size(max = 512) @Pattern(regexp = "^(https?://|/).*", message = "La URL de evidencia debe usar http(s):// o ruta relativa") String> evidenceUrls,
        @JsonAlias("direccion") @NotBlank @Size(max = 500) String address,
        @JsonAlias("latitud") @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @JsonAlias("longitud") @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude) {

    public OtApiRequest {
        faultDescription = TextoPlano.limpiar(faultDescription);
        address = TextoPlano.limpiar(address);
        evidenceUrls = TextoPlano.limpiarCada(evidenceUrls);
    }

    public Point toPoint() {
        return new Point(latitude, longitude);
    }
}
