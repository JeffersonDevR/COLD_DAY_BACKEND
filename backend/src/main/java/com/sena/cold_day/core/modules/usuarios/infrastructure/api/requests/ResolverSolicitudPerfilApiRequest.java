package com.sena.cold_day.core.modules.usuarios.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body de {@code PATCH /api/v1/admin/solicitudes-perfil/{id}/resolver}. */
public record ResolverSolicitudPerfilApiRequest(
        @JsonAlias("aprobar") @NotNull Boolean approve,
        @JsonAlias("motivoRechazo") @Size(max = 500) String rejectionReason) {

    public ResolverSolicitudPerfilApiRequest {
        rejectionReason = TextoPlano.limpiar(rejectionReason);
    }
}
