package com.sena.cold_day.core.modules.tecnicos.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import java.util.Set;

import com.sena.cold_day.core.modules.tecnicos.domain.entities.Certificacion;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.CategoriaServicio;
import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TecnicoApiRequest(
        @JsonAlias("nombre") @NotBlank String name,
        @JsonAlias("correo") @NotBlank @Email String email,
        @NotBlank @Size(min = 8, max = 72) String password,
        @JsonAlias("telefono") String phone,
        @JsonAlias("numeroIdentificacion") String idNumber,
        @JsonAlias("fotoUrl") String photoUrl,
        @JsonAlias("categoriasServicio") Set<CategoriaServicio> serviceCategories,
        @JsonAlias("certificaciones") Set<Certificacion> certifications,
        @JsonAlias("aceptaHabeasData") @NotNull Boolean acceptsDataPolicy) {

    public TecnicoApiRequest {
        // Free-text normalization only: password stays byte-for-byte intact.
        name = TextoPlano.limpiar(name);
        email = TextoPlano.limpiar(email);
        phone = TextoPlano.limpiar(phone);
        idNumber = TextoPlano.limpiar(idNumber);
    }
}
