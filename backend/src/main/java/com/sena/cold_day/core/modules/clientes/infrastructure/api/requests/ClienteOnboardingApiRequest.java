package com.sena.cold_day.core.modules.clientes.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.modules.clientes.domain.valueobjects.TipoCliente;
import com.sena.cold_day.core.shared.domain.Point;
import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Alta pública de cliente: crea el Usuario (rol CLIENTE) y su perfil en una sola
 * transacción (mismo patrón que {@code /api/v1/tecnicos}). Por eso incluye la
 * identidad y no un {@code usuarioId}.
 * {@code tipoCliente}, {@code calle}, {@code ciudad}, {@code barrio} y {@code ubicacion} son opcionales:
 * el registro es minimo y la direccion se captura al crear la OT.
 */
public record ClienteOnboardingApiRequest(
        @JsonAlias("nombre") @NotBlank String name,
        @JsonAlias("correo") @NotBlank @Email String email,
        @NotBlank @Size(min = 8, max = 72) String password,
        @JsonAlias("telefono") String phone,
        @JsonAlias("fotoUrl") String photoUrl,
        @JsonAlias("tipoCliente") TipoCliente clientType,
        @JsonAlias("calle") String street,
        @JsonAlias("ciudad") String city,
        @JsonAlias("barrio") String neighborhood,
        @JsonAlias("ubicacion") Point location,
        @JsonAlias("aceptaHabeasData") @NotNull Boolean acceptsDataPolicy) {

    public ClienteOnboardingApiRequest {
        // Free-text normalization only: password stays byte-for-byte intact.
        name = TextoPlano.limpiar(name);
        email = TextoPlano.limpiar(email);
        phone = TextoPlano.limpiar(phone);
        street = TextoPlano.limpiar(street);
        city = TextoPlano.limpiar(city);
        neighborhood = TextoPlano.limpiar(neighborhood);
    }
}
