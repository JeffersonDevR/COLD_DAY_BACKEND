package com.sena.cold_day.core.modules.pagos.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;

public record PagoAprobado(
        UUID pagoId,
        UUID otId,
        TipoPago tipo,
        String pasarela,
        Instant aprobadoEn) {
}
