package com.sena.cold_day.core.modules.administracion.infrastructure.config;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Porcentajes de comision (prefijo {@code app.comisiones}), modificables por
 * entorno sin migracion: el del tecnico sobre mano de obra y visita, y uno
 * aparte sobre los repuestos. Un valor fuera de 0..1 detiene el arranque.
 */
@ConfigurationProperties(prefix = "app.comisiones")
public record ComisionesProperties(BigDecimal tecnicoPorcentaje, BigDecimal repuestosPorcentaje) {

    public static final BigDecimal PORCENTAJE_POR_DEFECTO = new BigDecimal("0.15");

    public ComisionesProperties {
        tecnicoPorcentaje = validar(tecnicoPorcentaje, "tecnico-porcentaje");
        repuestosPorcentaje = validar(repuestosPorcentaje, "repuestos-porcentaje");
    }

    private static BigDecimal validar(BigDecimal valor, String clave) {
        if (valor == null) {
            return PORCENTAJE_POR_DEFECTO;
        }
        if (valor.signum() < 0 || valor.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("app.comisiones." + clave + " debe estar entre 0 y 1");
        }
        return valor;
    }
}
