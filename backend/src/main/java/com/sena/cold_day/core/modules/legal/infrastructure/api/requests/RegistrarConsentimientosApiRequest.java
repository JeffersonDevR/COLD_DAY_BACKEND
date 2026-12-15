package com.sena.cold_day.core.modules.legal.infrastructure.api.requests;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegistrarConsentimientosApiRequest(
        @NotEmpty(message = "debe incluir al menos un documento")
        @Valid
        List<ItemApiRequest> consentimientos,
        @Size(max = 128, message = "dispositivoId no puede superar 128 caracteres")
        String dispositivoId) {

    public record ItemApiRequest(
            @NotNull(message = "es obligatorio")
            UUID documentoLegalId,
            @NotNull(message = "es obligatorio")
            Boolean aceptado) {
    }
}
