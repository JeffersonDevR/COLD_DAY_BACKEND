package com.sena.cold_day.core.modules.legal.infrastructure.api.responses;

import java.time.Instant;
import java.util.UUID;

import com.sena.cold_day.core.modules.legal.domain.entities.ConsentimientoUsuario;
import com.sena.cold_day.core.modules.legal.domain.valueobjects.TipoDocumentoLegal;

public record ConsentimientoRegistradoApiResponse(
        UUID id,
        UUID documentoLegalId,
        TipoDocumentoLegal tipoDocumento,
        String versionAceptada,
        boolean aceptado,
        Instant fechaHoraUtc) {

    public static ConsentimientoRegistradoApiResponse fromDomain(ConsentimientoUsuario domain) {
        return new ConsentimientoRegistradoApiResponse(
                domain.getId(),
                domain.getDocumentoLegalId(),
                domain.getTipoDocumento(),
                domain.getVersionAceptada(),
                domain.isAceptado(),
                domain.getFechaHoraUtc());
    }
}
