package com.sena.cold_day.core.modules.administracion.application.usecases;

import java.time.Clock;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.administracion.application.dto.LiquidacionResponse;
import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.events.LiquidacionRechazada;
import com.sena.cold_day.core.modules.administracion.domain.exception.LiquidacionNoEncontradaException;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.TecnicoNoEncontradoException;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoOperativo;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoValidacion;

/**
 * Admin/Contable retiran una aprobación (automática o manual): la liquidación vuelve a RECHAZADA y el
 * técnico queda bloqueado. Una orden en curso no se corta; se bloquea al cerrarla.
 */
@Service
public class RevocarAprobacionUseCase {

    private final LiquidacionRepository liquidaciones;
    private final TecnicoRepository tecnicos;
    private final OtRepository ots;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public RevocarAprobacionUseCase(LiquidacionRepository liquidaciones, TecnicoRepository tecnicos,
            OtRepository ots, ApplicationEventPublisher events, Clock clock) {
        this.liquidaciones = liquidaciones;
        this.tecnicos = tecnicos;
        this.ots = ots;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public LiquidacionResponse revocar(LiquidacionId id, String motivo) {
        Liquidacion liquidacion = liquidaciones.buscarPorId(id)
                .orElseThrow(() -> new LiquidacionNoEncontradaException(id));
        liquidacion.revocar(motivo, clock.instant());
        Liquidacion guardada = liquidaciones.save(liquidacion);
        Tecnico tecnico = tecnicos.findByIdAndActivoTrue(guardada.getTecnicoId())
                .orElseThrow(() -> new TecnicoNoEncontradoException(guardada.getTecnicoId()));
        // Un técnico no aprobado (suspendido) no admite el bloqueo; la deuda igual le impide aceptar órdenes.
        if (tecnico.getEstadoValidacion() == EstadoValidacion.APROBADO
                && tecnico.getEstadoOperativo() != EstadoOperativo.OCUPADO) {
            tecnico.bloquearPorLiquidacion();
            tecnicos.save(tecnico);
        }
        events.publishEvent(new LiquidacionRechazada(guardada.getId(), motivo));
        return LiquidacionResponse.fromDomain(guardada)
                .conOtCodigo(ots.buscarPorId(guardada.getOtId()).map(Ot::getCodigo).orElse(null));
    }
}
