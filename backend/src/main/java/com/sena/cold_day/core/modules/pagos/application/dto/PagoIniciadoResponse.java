package com.sena.cold_day.core.modules.pagos.application.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.EstadoPago;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;

public record PagoIniciadoResponse(
        UUID id,
        UUID otId,
        TipoPago tipo,
        String pasarela,
        String referenciaExterna,
        BigDecimal monto,
        BigDecimal valorBase,
        BigDecimal valorImpuestos,
        BigDecimal valorComisionPlataforma,
        BigDecimal valorTotal,
        String moneda,
        EstadoPago estado,
        String checkoutUrl,
        Instant creadoEn) {

    public static PagoIniciadoResponse from(Pago pago, String checkoutUrl) {
        BigDecimal total = pago.getMonto();
        return new PagoIniciadoResponse(
                pago.getId().valor(),
                pago.getOtId(),
                pago.getTipo(),
                pago.getPasarela(),
                pago.getReferenciaExterna(),
                total,
                total,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                total,
                pago.getMoneda(),
                pago.getEstado(),
                checkoutUrl,
                pago.getCreadoEn());
    }
}
