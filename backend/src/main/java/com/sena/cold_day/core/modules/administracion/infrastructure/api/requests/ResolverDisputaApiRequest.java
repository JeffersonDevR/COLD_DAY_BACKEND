package com.sena.cold_day.core.modules.administracion.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Resolucion de la disputa por el administrador (RF-F1-25): con acuerdo la OT
 * se finaliza; sin acuerdo se cancela sin cobro.
 */
public record ResolverDisputaApiRequest(
        @JsonAlias("conAcuerdo") @NotNull Boolean withAgreement,
        @JsonAlias("resolucion") @NotBlank @Size(max = 1000) String resolution) {

    public ResolverDisputaApiRequest {
        resolution = TextoPlano.limpiar(resolution);
    }
}
