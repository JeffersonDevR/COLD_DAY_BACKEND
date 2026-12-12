package com.sena.cold_day.core.modules.administracion.domain.aggregates;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.sena.cold_day.core.modules.administracion.domain.valueobjects.BeneficiarioReparto;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.ConceptoReparto;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoReparto;

/**
 * Una porcion del cobro de una orden: lo bruto, la comision que retiene la
 * plataforma y lo neto que le corresponde al beneficiario.
 */
public record LineaReparto(
        UUID id,
        UUID otId,
        BeneficiarioReparto beneficiario,
        UUID beneficiarioId,
        ConceptoReparto concepto,
        BigDecimal bruto,
        BigDecimal porcentajeComision,
        BigDecimal comision,
        BigDecimal neto,
        EstadoReparto estado,
        Instant creadaEn) {
}
