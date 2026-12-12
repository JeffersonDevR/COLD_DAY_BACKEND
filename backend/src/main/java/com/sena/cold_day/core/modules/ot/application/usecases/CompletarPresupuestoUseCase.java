package com.sena.cold_day.core.modules.ot.application.usecases;

import java.math.BigDecimal;
import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.ot.application.dto.OtResponse;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.exception.OtNoEncontradoException;
import com.sena.cold_day.core.modules.ot.domain.exception.PresupuestoRepuestosException;
import com.sena.cold_day.core.modules.ot.domain.exception.TecnicoNoAsignadoException;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.proveedores.application.usecases.TotalRepuestosOtUseCase;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.PerfilTecnicoNoEncontradoException;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

/**
 * El tecnico asignado completa el presupuesto cuando los proveedores ya pusieron
 * precio: los repuestos son la suma de esos precios mas los repuestos propios
 * que declare. El total lo calcula el servidor; la app nunca lo envia.
 */
@Service
public class CompletarPresupuestoUseCase {

    private final OtRepository otRepository;
    private final TecnicoRepository tecnicoRepository;
    private final TotalRepuestosOtUseCase totalRepuestos;
    private final Clock clock;

    public CompletarPresupuestoUseCase(OtRepository otRepository, TecnicoRepository tecnicoRepository,
            TotalRepuestosOtUseCase totalRepuestos, Clock clock) {
        this.otRepository = otRepository;
        this.tecnicoRepository = tecnicoRepository;
        this.totalRepuestos = totalRepuestos;
        this.clock = clock;
    }

    @Transactional
    public OtResponse completar(UsuarioId usuarioId, OtId otId, BigDecimal repuestosPropios) {
        Ot ot = otRepository.buscarPorId(otId).orElseThrow(() -> new OtNoEncontradoException(otId));
        Tecnico tecnico = tecnicoRepository.findByUsuarioIdAndActivoTrue(usuarioId.valor())
                .orElseThrow(() -> new PerfilTecnicoNoEncontradoException(usuarioId.valor()));
        if (!tecnico.getId().equals(ot.getTecnicoId())) {
            throw new TecnicoNoAsignadoException(otId, tecnico.getId());
        }
        BigDecimal propios = repuestosPropios == null ? BigDecimal.ZERO : repuestosPropios;
        if (propios.signum() < 0) {
            throw new IllegalArgumentException("Los repuestos propios no pueden ser negativos");
        }
        // Antes de consultar precios: sin repuestos pendientes no hay nada que completar.
        if (!ot.esperaPrecioDeRepuestos()) {
            throw new PresupuestoRepuestosException("El presupuesto no tiene repuestos pendientes de precio");
        }
        BigDecimal deProveedores = totalRepuestos.total(otId.valor());
        ot.completarRepuestos(deProveedores.add(propios), clock.instant());
        return OtResponse.fromDomain(otRepository.save(ot));
    }
}
