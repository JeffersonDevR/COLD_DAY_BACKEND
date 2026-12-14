package com.sena.cold_day.core.modules.administracion.domain.aggregates;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import com.sena.cold_day.core.modules.administracion.domain.valueobjects.BeneficiarioReparto;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.ConceptoReparto;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoReparto;

/**
 * Reparto del cobro de una orden. La plataforma retiene el total que paga el
 * cliente y de ahi sale lo de cada parte: el tecnico (mano de obra y visita, y
 * sus repuestos propios), cada proveedor (sus repuestos) y la plataforma (la
 * suma de las comisiones). La comision de repuestos es aparte de la del tecnico.
 */
public final class RepartoCobro {

    /** Lo que cobro un proveedor por los repuestos de un pedido. */
    public record RepuestoProveedor(UUID proveedorId, BigDecimal precio) {
    }

    private final List<LineaReparto> lineas;

    private RepartoCobro(List<LineaReparto> lineas) {
        this.lineas = lineas;
    }

    @SuppressWarnings("java:S107") // Todas las entradas del calculo; un objeto parametro solo las moveria.
    public static RepartoCobro calcular(UUID otId, UUID tecnicoId, BigDecimal manoDeObraYVisita,
            BigDecimal repuestosPropios, List<RepuestoProveedor> repuestosProveedor,
            BigDecimal porcentajeTecnico, BigDecimal porcentajeRepuestos, Instant ahora) {
        validarPorcentaje(porcentajeTecnico);
        validarPorcentaje(porcentajeRepuestos);
        List<LineaReparto> lineas = new ArrayList<>();
        lineas.add(linea(otId, BeneficiarioReparto.TECNICO, tecnicoId, ConceptoReparto.MANO_DE_OBRA,
                noNegativo(manoDeObraYVisita), porcentajeTecnico, ahora));
        if (noNegativo(repuestosPropios).signum() > 0) {
            lineas.add(linea(otId, BeneficiarioReparto.TECNICO, tecnicoId, ConceptoReparto.REPUESTOS_PROPIOS,
                    repuestosPropios, porcentajeRepuestos, ahora));
        }
        for (RepuestoProveedor repuesto : repuestosProveedor) {
            lineas.add(linea(otId, BeneficiarioReparto.PROVEEDOR, repuesto.proveedorId(),
                    ConceptoReparto.REPUESTOS_PROVEEDOR, repuesto.precio(), porcentajeRepuestos, ahora));
        }
        BigDecimal comisiones = lineas.stream().map(LineaReparto::comision).reduce(BigDecimal.ZERO, BigDecimal::add);
        lineas.add(new LineaReparto(UUID.randomUUID(), otId, BeneficiarioReparto.PLATAFORMA, null,
                ConceptoReparto.COMISION, comisiones, BigDecimal.ZERO, BigDecimal.ZERO, comisiones,
                EstadoReparto.RETENIDO, ahora));
        return new RepartoCobro(lineas);
    }

    public List<LineaReparto> getLineas() {
        return Collections.unmodifiableList(lineas);
    }

    /** Lo que se queda la plataforma: la suma de todas las comisiones. */
    public BigDecimal comisionPlataforma() {
        return lineas.stream().filter(l -> l.concepto() == ConceptoReparto.COMISION)
                .map(LineaReparto::neto).findFirst().orElse(BigDecimal.ZERO);
    }

    private static LineaReparto linea(UUID otId, BeneficiarioReparto beneficiario, UUID beneficiarioId,
            ConceptoReparto concepto, BigDecimal bruto, BigDecimal porcentaje, Instant ahora) {
        BigDecimal comision = bruto.multiply(porcentaje).setScale(2, RoundingMode.HALF_UP);
        return new LineaReparto(UUID.randomUUID(), otId, beneficiario, beneficiarioId, concepto, bruto, porcentaje,
                comision, bruto.subtract(comision), EstadoReparto.RETENIDO, ahora);
    }

    private static BigDecimal noNegativo(BigDecimal valor) {
        return valor == null || valor.signum() < 0 ? BigDecimal.ZERO : valor;
    }

    private static void validarPorcentaje(BigDecimal porcentaje) {
        if (porcentaje == null || porcentaje.signum() < 0 || porcentaje.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("El porcentaje de comision debe estar entre 0 y 1");
        }
    }
}
