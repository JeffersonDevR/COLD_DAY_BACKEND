package com.sena.cold_day.core.modules.legal.infrastructure.api.responses;

import java.time.Instant;
import java.util.UUID;

import com.sena.cold_day.core.modules.legal.domain.aggregates.DocumentoLegal;
import com.sena.cold_day.core.modules.legal.domain.valueobjects.TipoDocumentoLegal;

public record DocumentoLegalApiResponse(
        UUID id,
        TipoDocumentoLegal tipo,
        String version,
        String titulo,
        String urlPublica,
        String contenidoHashSha256,
        boolean obligatorio,
        Instant vigenteDesde) {

    public static DocumentoLegalApiResponse fromDomain(DocumentoLegal domain) {
        return new DocumentoLegalApiResponse(
                domain.getId(),
                domain.getTipo(),
                domain.getVersion(),
                domain.getTitulo(),
                domain.getUrlPublica(),
                domain.getContenidoHashSha256(),
                domain.isObligatorio(),
                domain.getVigenteDesde());
    }
}
