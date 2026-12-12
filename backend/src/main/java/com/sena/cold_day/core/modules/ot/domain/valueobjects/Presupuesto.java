package com.sena.cold_day.core.modules.ot.domain.valueobjects;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * Budget presented to the client for approval (RF-F1-11/RF-F1-20, design D1).
 *
 * <p>{@code repuestosPendientes} marca un presupuesto cuyos repuestos todavia
 * esperan el precio de los proveedores: el cliente no puede aprobarlo hasta que
 * el tecnico lo complete. Los presupuestos guardados antes no traen el campo y
 * se leen como completos.
 */
public record Presupuesto(
        BigDecimal costoManoObra,
        BigDecimal costoRepuestos,
        Instant emitidoEn,
        boolean repuestosPendientes) {

    public Presupuesto {
        Objects.requireNonNull(costoManoObra, "El costo de mano de obra es requerido");
        Objects.requireNonNull(costoRepuestos, "El costo de repuestos es requerido");
        Objects.requireNonNull(emitidoEn, "El momento de emision es requerido");
    }

    /** Presupuesto completo: mano de obra y repuestos ya tienen precio. */
    public Presupuesto(BigDecimal costoManoObra, BigDecimal costoRepuestos, Instant emitidoEn) {
        this(costoManoObra, costoRepuestos, emitidoEn, false);
    }

    /** Mano de obra fijada; los repuestos esperan el precio de los proveedores. */
    public static Presupuesto conRepuestosPendientes(BigDecimal costoManoObra, Instant emitidoEn) {
        return new Presupuesto(costoManoObra, BigDecimal.ZERO, emitidoEn, true);
    }

    /** Fija el total de repuestos y deja el presupuesto listo para el cliente. */
    public Presupuesto conRepuestos(BigDecimal costoRepuestos, Instant ahora) {
        return new Presupuesto(costoManoObra, costoRepuestos, ahora, false);
    }
}
