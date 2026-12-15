package com.sena.cold_day.core.modules.legal.infrastructure.api.responses;

import java.util.List;

import com.sena.cold_day.core.modules.legal.application.dto.EstadoConsentimientoResponse;

public record EstadoConsentimientoApiResponse(
        boolean alDia,
        List<DocumentoLegalApiResponse> documentosPendientes) {

    public static EstadoConsentimientoApiResponse from(EstadoConsentimientoResponse response) {
        return new EstadoConsentimientoApiResponse(
                response.alDia(),
                response.documentosPendientes().stream()
                        .map(DocumentoLegalApiResponse::fromDomain)
                        .toList());
    }
}
