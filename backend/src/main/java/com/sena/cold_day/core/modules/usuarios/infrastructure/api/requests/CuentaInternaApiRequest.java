package com.sena.cold_day.core.modules.usuarios.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CuentaInternaApiRequest(
        @JsonAlias("nombre") @NotBlank @Size(max = 255) String name,
        @JsonAlias("correo") @NotBlank @Email @Size(max = 255) String email,
        @JsonAlias("rol") @NotNull Rol role) {

    public CuentaInternaApiRequest {
        name = TextoPlano.limpiar(name);
        email = TextoPlano.limpiar(email);
    }
}
