package com.sena.cold_day.core.modules.pqrs.infrastructure.api.requests;

import java.util.UUID;

import com.sena.cold_day.core.modules.pqrs.domain.valueobjects.TipoPqrs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RadicarPqrsApiRequest(
        UUID otId,
        @NotNull(message = "es obligatorio")
        TipoPqrs tipo,
        @NotBlank(message = "es obligatoria")
        @Size(max = 4000, message = "no puede superar 4000 caracteres")
        String descripcion) {
}
