package com.sena.cold_day.core.modules.ot.infrastructure.api.requests;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonAlias;

import jakarta.validation.constraints.DecimalMin;

/**
 * Repuestos propios del tecnico que se suman a los precios de los proveedores al
 * completar el presupuesto. Opcional: sin cuerpo o sin valor cuentan como cero.
 */
public record CompletarPresupuestoApiRequest(
        @JsonAlias("repuestosPropios") @DecimalMin("0.0") BigDecimal ownParts) {
}
