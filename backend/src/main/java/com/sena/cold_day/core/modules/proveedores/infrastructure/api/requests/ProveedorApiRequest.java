package com.sena.cold_day.core.modules.proveedores.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.modules.proveedores.application.dto.ProveedorRequest;
import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Wire contract for supplier registration, public since self-registration was
 * opened: {@code correo}, {@code nombre}, {@code password}, {@code razonSocial}
 * and {@code nit} are required; a missing or invalid field is rejected with 400.
 * The supplier asserts Habeas Data consent itself ({@code aceptaHabeasData}) —
 * there is no administrator asserting it on their behalf any more.
 *
 * <p>There is deliberately NO {@code rol} component. The role is not input, it
 * is an output: {@code RegistrarProveedorUseCase} applies {@code Rol.PROVEEDOR}
 * at creation. Because the record does not declare the field, a client-supplied
 * {@code "rol"} is an unknown JSON property, Jackson drops it, and the account
 * is created with the only role this endpoint can ever grant. This is the same
 * closure {@code POST /api/v1/usuarios} relies on, and it is what stops a public
 * registration endpoint from being a privilege-escalation vector.
 */
public record ProveedorApiRequest(
        @JsonAlias("nombre") @NotBlank String name,
        @JsonAlias("correo") @NotBlank @Email String email,
        @NotBlank @Size(min = 8, max = 72) String password,
        @JsonAlias("telefono") String phone,
        @JsonAlias("razonSocial") String businessName,
        @JsonAlias("nit") String taxId,
        @JsonAlias("aceptaHabeasData") @NotNull Boolean acceptsDataPolicy) {

    public ProveedorApiRequest {
        // Free-text normalization only: password stays byte-for-byte intact.
        name = TextoPlano.limpiar(name);
        email = TextoPlano.limpiar(email);
        phone = TextoPlano.limpiar(phone);
        businessName = TextoPlano.limpiar(businessName);
        taxId = TextoPlano.limpiar(taxId);
    }

    public ProveedorRequest toApplicationRequest() {
        return new ProveedorRequest(name, email, password, phone, businessName, taxId,
                Boolean.TRUE.equals(acceptsDataPolicy));
    }
}
