package com.sena.cold_day.core.modules.administracion.application.usecases;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.RepartoCobro;
import com.sena.cold_day.core.modules.administracion.domain.repository.RepartoCobroRepository;
import com.sena.cold_day.core.modules.administracion.infrastructure.config.ComisionesProperties;
import com.sena.cold_day.core.modules.proveedores.application.usecases.TotalRepuestosOtUseCase;

/**
 * Registra el reparto del cobro de una orden al cerrarla y devuelve la comision
 * total de la plataforma. Los repuestos de proveedores salen de sus precios
 * aceptados; lo que el presupuesto tenga de mas son repuestos propios del tecnico.
 */
@Service
public class RegistrarRepartoCobroUseCase {

    private final RepartoCobroRepository repartos;
    private final TotalRepuestosOtUseCase repuestos;
    private final ComisionesProperties comisiones;

    public RegistrarRepartoCobroUseCase(RepartoCobroRepository repartos, TotalRepuestosOtUseCase repuestos,
            ComisionesProperties comisiones) {
        this.repartos = repartos;
        this.repuestos = repuestos;
        this.comisiones = comisiones;
    }

    @Transactional
    public BigDecimal registrar(UUID otId, UUID tecnicoId, BigDecimal manoDeObraYVisita, BigDecimal costoRepuestos,
            Instant ahora) {
        List<RepartoCobro.RepuestoProveedor> deProveedores = repuestos.cobrados(otId).stream()
                .map(cobrado -> new RepartoCobro.RepuestoProveedor(cobrado.proveedorId(), cobrado.precio()))
                .toList();
        BigDecimal totalProveedores = deProveedores.stream().map(RepartoCobro.RepuestoProveedor::precio)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal propios = costoRepuestos == null ? BigDecimal.ZERO : costoRepuestos.subtract(totalProveedores);
        RepartoCobro reparto = RepartoCobro.calcular(otId, tecnicoId, manoDeObraYVisita, propios, deProveedores,
                comisiones.tecnicoPorcentaje(), comisiones.repuestosPorcentaje(), ahora);
        repartos.guardar(reparto);
        return reparto.comisionPlataforma();
    }

    /** Comision de la visita sola: la que no debe consignar el tecnico si se pago en linea. */
    public BigDecimal comisionDeVisita(BigDecimal visita) {
        return visita.multiply(comisiones.tecnicoPorcentaje()).setScale(2, RoundingMode.HALF_UP);
    }
}
