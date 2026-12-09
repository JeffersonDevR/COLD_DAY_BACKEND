package com.sena.cold_day.core.modules.ot.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.Size;

/** Optional free-text reason for rejecting a presented budget (RF-F1-20). */
public record RechazoPresupuestoApiRequest(
        @JsonAlias("motivo") @Size(max = 500) String reason) {

    public RechazoPresupuestoApiRequest {
        reason = TextoPlano.limpiar(reason);
    }
}
