package com.sena.cold_day.core.modules.tecnicos.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record DocumentoTecnicoApiRequest(
        @JsonAlias("tipo") @NotBlank String type,
        @JsonAlias("fechaExpedicion") @NotNull java.time.LocalDate issueDate,
        @JsonAlias("fechaVencimiento") java.time.LocalDate expiryDate) {

    public DocumentoTecnicoApiRequest {
        type = TextoPlano.limpiar(type);
    }
}
