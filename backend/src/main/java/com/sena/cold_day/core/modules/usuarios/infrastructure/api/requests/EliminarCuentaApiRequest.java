package com.sena.cold_day.core.modules.usuarios.infrastructure.api.requests;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

public record EliminarCuentaApiRequest(
        @NotNull(message = "es obligatorio")
        @AssertTrue(message = "debes confirmar la eliminacion de tu cuenta")
        Boolean confirmado) {
}
