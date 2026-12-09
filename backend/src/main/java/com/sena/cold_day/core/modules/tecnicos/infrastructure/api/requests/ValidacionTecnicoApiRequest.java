package com.sena.cold_day.core.modules.tecnicos.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.NotBlank;

/** Body of PATCH /api/v1/tecnicos/{id}/validacion (CU-03, rol ADMINISTRADOR). */
public record ValidacionTecnicoApiRequest(
        @JsonAlias("accion") @NotBlank String action,
        @JsonAlias("motivo") String reason) {

    public ValidacionTecnicoApiRequest {
        reason = TextoPlano.limpiar(reason);
    }

    public boolean esAprobar() {
        return "APROBAR".equalsIgnoreCase(action);
    }
}
