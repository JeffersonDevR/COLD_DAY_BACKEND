package com.sena.cold_day.core.modules.ot.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record CalificarOtApiRequest(
        @JsonAlias("estrellas") @Min(1) @Max(5) int stars,
        @JsonAlias("comentario") @Size(max = 1000) String comment) {

    public CalificarOtApiRequest {
        comment = TextoPlano.limpiar(comment);
    }
}
