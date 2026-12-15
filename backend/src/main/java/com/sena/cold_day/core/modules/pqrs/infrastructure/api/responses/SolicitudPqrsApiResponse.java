package com.sena.cold_day.core.modules.pqrs.infrastructure.api.responses;

import java.time.Instant;
import java.util.UUID;

import com.sena.cold_day.core.modules.pqrs.domain.aggregates.SolicitudPqrs;
import com.sena.cold_day.core.modules.pqrs.domain.valueobjects.EstadoPqrs;
import com.sena.cold_day.core.modules.pqrs.domain.valueobjects.TipoPqrs;

public record SolicitudPqrsApiResponse(
        UUID id,
        String numeroRadicado,
        UUID otId,
        TipoPqrs tipo,
        String descripcion,
        EstadoPqrs estado,
        Instant fechaCreacionUtc,
        Instant fechaLimiteRespuestaUtc) {

    public static SolicitudPqrsApiResponse fromDomain(SolicitudPqrs domain) {
        return new SolicitudPqrsApiResponse(
                domain.getId(),
                domain.getNumeroRadicado(),
                domain.getOtId(),
                domain.getTipo(),
                domain.getDescripcion(),
                domain.getEstado(),
                domain.getFechaCreacionUtc(),
                domain.getFechaLimiteRespuestaUtc());
    }
}
