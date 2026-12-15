package com.sena.cold_day.core.modules.legal.application.dto;

import java.util.List;

import com.sena.cold_day.core.modules.legal.domain.aggregates.DocumentoLegal;

public record EstadoConsentimientoResponse(boolean alDia, List<DocumentoLegal> documentosPendientes) {
}
