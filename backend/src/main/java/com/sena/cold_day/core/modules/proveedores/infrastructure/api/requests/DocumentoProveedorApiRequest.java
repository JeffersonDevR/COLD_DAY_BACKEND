package com.sena.cold_day.core.modules.proveedores.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import java.time.LocalDate;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.NotBlank;

public record DocumentoProveedorApiRequest(@JsonAlias("tipo") @NotBlank String type, @JsonAlias("fechaVencimiento") LocalDate expiryDate) {

    public DocumentoProveedorApiRequest {
        type = TextoPlano.limpiar(type);
    }
}
