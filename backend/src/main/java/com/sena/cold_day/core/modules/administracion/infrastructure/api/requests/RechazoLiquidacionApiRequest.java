package com.sena.cold_day.core.modules.administracion.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Rechazo del comprobante por el administrador (CU-13, flujo alterno 2a). */
public record RechazoLiquidacionApiRequest(
        @JsonAlias("motivo") @NotBlank @Size(max = 500) String reason) {

    public RechazoLiquidacionApiRequest {
        reason = TextoPlano.limpiar(reason);
    }
}
