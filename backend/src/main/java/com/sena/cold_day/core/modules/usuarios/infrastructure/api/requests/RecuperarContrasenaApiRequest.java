package com.sena.cold_day.core.modules.usuarios.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record RecuperarContrasenaApiRequest(
        @JsonAlias("correo") @NotBlank @Email String email) {

    public RecuperarContrasenaApiRequest {
        email = TextoPlano.limpiar(email);
    }
}
