package com.sena.cold_day.core.modules.usuarios.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body de {@code POST /api/v1/solicitudes-perfil}: perfil deseado y motivacion. */
public record SolicitudPerfilApiRequest(
        @JsonAlias("perfilDeseado") @NotNull Rol desiredProfile,
        @JsonAlias("motivacion") @NotBlank @Size(max = 1000) String motivation) {

    public SolicitudPerfilApiRequest {
        motivation = TextoPlano.limpiar(motivation);
    }
}
