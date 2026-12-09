package com.sena.cold_day.core.modules.proveedores.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.NotBlank;

/** Body of PATCH /api/v1/proveedores/{id}/validacion (rol ADMINISTRADOR). */
public record ValidacionProveedorApiRequest(@JsonAlias("accion") @NotBlank String action, @JsonAlias("motivo") String reason) {

    public ValidacionProveedorApiRequest {
        reason = TextoPlano.limpiar(reason);
    }

    public boolean esAprobar() {
        return "APROBAR".equalsIgnoreCase(action);
    }
}
