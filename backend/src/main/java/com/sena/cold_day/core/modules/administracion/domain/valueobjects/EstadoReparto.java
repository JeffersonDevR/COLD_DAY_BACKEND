package com.sena.cold_day.core.modules.administracion.domain.valueobjects;

/**
 * Ciclo de vida del dinero retenido por la plataforma:
 * RETENIDO -> EN_DISPUTA (si se abre disputa) | LISTO_PARA_PAGO (tras ventana de cierre)
 * -> LIQUIDADO (transferido al beneficiario) | REVERTIDO (reembolsado al cliente).
 */
public enum EstadoReparto {
    RETENIDO,
    EN_DISPUTA,
    LISTO_PARA_PAGO,
    LIQUIDADO,
    REVERTIDO
}
