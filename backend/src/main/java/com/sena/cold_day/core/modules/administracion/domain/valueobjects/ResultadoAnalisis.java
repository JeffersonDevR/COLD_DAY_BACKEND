package com.sena.cold_day.core.modules.administracion.domain.valueobjects;

/** Lo que el análisis automático encontró en el comprobante: el monto esperado y la referencia enviada. */
public record ResultadoAnalisis(boolean coincideMonto, boolean coincideReferencia) {

    /** Solo se aprueba sin una persona si ambos coinciden. */
    public boolean aprobable() {
        return coincideMonto && coincideReferencia;
    }
}
