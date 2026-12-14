package com.sena.cold_day.core.modules.administracion.application.usecases;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.sena.cold_day.core.modules.administracion.domain.events.DisputaAbierta;
import com.sena.cold_day.core.modules.administracion.domain.events.DisputaResuelta;
import com.sena.cold_day.core.modules.administracion.domain.repository.DisputaRepository;
import com.sena.cold_day.core.modules.administracion.domain.repository.RepartoCobroRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoReparto;

/**
 * Congela y libera las lineas de reparto retenidas segun el ciclo de disputas.
 */
@Component
public class RepartoDisputaListener {

    private final DisputaRepository disputaRepository;
    private final RepartoCobroRepository repartoCobroRepository;

    public RepartoDisputaListener(DisputaRepository disputaRepository,
            RepartoCobroRepository repartoCobroRepository) {
        this.disputaRepository = disputaRepository;
        this.repartoCobroRepository = repartoCobroRepository;
    }

    @EventListener
    public void alAbrirDisputa(DisputaAbierta evento) {
        disputaRepository.buscarPorId(evento.disputaId()).ifPresent(disputa ->
                repartoCobroRepository.actualizarEstadoPorOt(
                        disputa.getOtId().valor(),
                        EstadoReparto.RETENIDO,
                        EstadoReparto.EN_DISPUTA));
    }

    @EventListener
    public void alResolverDisputa(DisputaResuelta evento) {
        disputaRepository.buscarPorId(evento.disputaId()).ifPresent(disputa ->
                repartoCobroRepository.actualizarEstadoPorOt(
                        disputa.getOtId().valor(),
                        EstadoReparto.EN_DISPUTA,
                        evento.conAcuerdo() ? EstadoReparto.LISTO_PARA_PAGO : EstadoReparto.REVERTIDO));
    }
}
