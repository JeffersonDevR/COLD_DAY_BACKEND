package com.sena.cold_day.core.modules.ot.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.NotBlank;

public record PagarVisitaApiRequest(@JsonAlias("medioPago") @NotBlank String paymentMethod) {

    public PagarVisitaApiRequest {
        paymentMethod = TextoPlano.limpiar(paymentMethod);
    }
}
