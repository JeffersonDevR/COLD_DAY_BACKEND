package com.sena.cold_day.core.modules.administracion.domain.valueobjects;

/**
 * La plataforma retiene el dinero (RETENIDO) hasta liquidarlo a cada parte
 * (LIQUIDADO). Hoy el tecnico cobra en mano: las lineas quedan RETENIDO como
 * registro de lo que corresponde a cada uno.
 */
public enum EstadoReparto {
    RETENIDO,
    LIQUIDADO
}
