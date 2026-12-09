package com.sena.cold_day.core.modules.usuarios.infrastructure.api.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body de {@code POST /api/v1/usuarios/refresh}: el refresh token recibido en el login o en la renovacion previa. */
public record RefreshApiRequest(@NotBlank @Size(max = 200) String refreshToken) {
}
