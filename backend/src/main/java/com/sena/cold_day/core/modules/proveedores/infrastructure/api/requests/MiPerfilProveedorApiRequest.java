package com.sena.cold_day.core.modules.proveedores.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Datos comerciales que el proveedor completa despues del registro. */
public record MiPerfilProveedorApiRequest(
        @JsonAlias("razonSocial") @NotBlank @Size(max = 255) String businessName,
        @JsonAlias("nit") @NotBlank @Size(max = 50) String taxId) {

    public MiPerfilProveedorApiRequest {
        businessName = TextoPlano.limpiar(businessName);
        taxId = TextoPlano.limpiar(taxId);
    }
}
