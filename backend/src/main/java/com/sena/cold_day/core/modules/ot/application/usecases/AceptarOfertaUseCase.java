package com.sena.cold_day.core.modules.ot.application.usecases;

import com.sena.cold_day.core.modules.clientes.domain.repository.ClienteRepository;
import com.sena.cold_day.core.modules.legal.application.usecases.VerificarConsentimientoVigenteUseCase;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.TecnicoBloqueadoPorLiquidacionException;
import java.time.Clock;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.ot.application.dto.OtResponse;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.entities.OfertaOt;
import com.sena.cold_day.core.modules.ot.domain.entities.OtEstadoHistorial;
import com.sena.cold_day.core.modules.ot.domain.events.OtAsignada;
import com.sena.cold_day.core.modules.ot.domain.exception.ConteoAuxiliaresInvalidoException;
import com.sena.cold_day.core.modules.ot.domain.exception.OfertaExpiradaException;
import com.sena.cold_day.core.modules.ot.domain.exception.OfertaNoDisponibleException;
import com.sena.cold_day.core.modules.ot.domain.exception.OtNoEncontradoException;
import com.sena.cold_day.core.modules.ot.domain.repository.OfertaOtRepository;
import com.sena.cold_day.core.modules.ot.domain.repository.OtEstadoHistorialRepository;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.ActorOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.CambioEstado;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.EstadoOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OfertaEstado;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OfertaOtId;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.PerfilTecnicoNoEncontradoException;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.TecnicoAsignadoException;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

/**
 * RF-F1-09 / RNF-07 atomic acceptance (design D5). The conditional UPDATE on
 * the {@code ot} row is the cross-offer gate: only one concurrent accept can
 * flip {@code BUSCANDO_TECNICO -> ASIGNADA}. The winner then flips its own
 * offer ({@code WHERE estado='PENDIENTE' AND expira_en > ahora}), invalidates
 * the siblings, moves the technician to {@code OCUPADO}, appends the audited
 * {@code BUSCANDO_TECNICO -> ASIGNADA} history entry and publishes
 * {@link OtAsignada}. Every loser receives a domain conflict.
 *
 * <p>The whole flow is one transaction: if the technician can no longer take
 * the order (not approved / already busy) the assignment rolls back and the OT
 * returns to {@code BUSCANDO_TECNICO}. Expired offers are rejected lazily with
 * the injected {@link Clock}, so the sweep and the accept share one time source.
 */
@Service
public class AceptarOfertaUseCase {

    private final OfertaOtRepository ofertaRepository;
    private final OtRepository otRepository;
    private final OtEstadoHistorialRepository historialRepository;
    private final TecnicoRepository tecnicoRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final int maxAuxiliares;
    private final AceptarOfertaUseCase self;
    private final LiquidacionRepository liquidaciones;
    private final ClienteRepository clientes;
    private final VerificarConsentimientoVigenteUseCase verificarConsentimiento;

    public AceptarOfertaUseCase(OfertaOtRepository ofertaRepository, OtRepository otRepository,
            OtEstadoHistorialRepository historialRepository, TecnicoRepository tecnicoRepository,
            ApplicationEventPublisher events, Clock clock,
            @Value("${app.auxiliares.max:10}") int maxAuxiliares,
            @Lazy AceptarOfertaUseCase self,
            LiquidacionRepository liquidaciones, ClienteRepository clientes,
            VerificarConsentimientoVigenteUseCase verificarConsentimiento) {
        this.liquidaciones = liquidaciones;
        this.clientes = clientes;
        this.verificarConsentimiento = verificarConsentimiento;
        this.ofertaRepository = ofertaRepository;
        this.otRepository = otRepository;
        this.historialRepository = historialRepository;
        this.tecnicoRepository = tecnicoRepository;
        this.events = events;
        this.clock = clock;
        this.maxAuxiliares = maxAuxiliares;
        this.self = self == null ? this : self;
    }

    /** Acceptance without a body: zero auxiliares, exactly as before (aux.R1/S1.1). */
    @Transactional
    public OtResponse aceptar(UsuarioId usuarioId, OfertaOtId ofertaId) {
        return self.aceptar(usuarioId, ofertaId, 0);
    }

    @Transactional
    public OtResponse aceptar(UsuarioId usuarioId, OfertaOtId ofertaId, int auxiliaresRequeridos) {
        if (auxiliaresRequeridos < 0 || auxiliaresRequeridos > maxAuxiliares) {
            throw new ConteoAuxiliaresInvalidoException(
                    "auxiliaresRequeridos debe estar entre 0 y " + maxAuxiliares);
        }
        verificarConsentimiento.verificar(usuarioId, Rol.TECNICO);
        Tecnico tecnico = tecnicoRepository.findByUsuarioIdAndActivoTrue(usuarioId.valor())
                .orElseThrow(() -> new PerfilTecnicoNoEncontradoException(usuarioId.valor()));
        Instant ahora = clock.instant();

        OfertaOt oferta = ofertaRepository.buscarPorId(ofertaId)
                .orElseThrow(() -> new OfertaNoDisponibleException(ofertaId));
        if (!tecnico.getId().equals(oferta.getTecnicoId())) {
            throw new OfertaNoDisponibleException(ofertaId);
        }
        if (oferta.getEstado() != OfertaEstado.PENDIENTE) {
            throw new OfertaNoDisponibleException(ofertaId);
        }
        if (!oferta.estaVigente(ahora)) {
            throw new OfertaExpiradaException(ofertaId);
        }

        // Antes de tocar la orden: con deuda no se asigna nada.
        if (liquidaciones.existeBloqueadoraPara(tecnico.getId())) {
            throw new TecnicoBloqueadoPorLiquidacionException();
        }

        OtId otId = oferta.getOtId();
        // Nadie acepta su propia orden (la oferta pudo crearse antes de excluirlo del despacho).
        if (clientes.findByUsuarioId(usuarioId)
                .filter(propio -> otRepository.buscarPorId(otId)
                        .map(ot -> propio.getId().equals(ot.getClienteId()))
                        .orElse(false))
                .isPresent()) {
            throw new OfertaNoDisponibleException(ofertaId);
        }
        // AD2: the count rides the single conditional UPDATE; there is no post-bulk write.
        int asignadas = otRepository.intentarAsignar(otId, tecnico.getId(), ahora, oferta.getRadioKm(),
                auxiliaresRequeridos);
        if (asignadas == 0) {
            throw new OfertaNoDisponibleException(ofertaId);
        }

        if (ofertaRepository.intentarAceptar(ofertaId, ahora) == 0) {
            throw new OfertaNoDisponibleException(ofertaId);
        }
        ofertaRepository.invalidarPendientesDe(otId, OfertaEstado.CANCELADA, ahora);

        // A16: dos puertas, no una. La OT ya se cerro con un UPDATE condicional,
        // pero el tecnico no: dos ofertas de OTs distintas aceptadas en paralelo
        // leian DISPONIBLE y ambas escribian OCUPADO. Se valida en el dominio (para
        // dar el mensaje correcto) SIN mutar el agregado, y el paso a OCUPADO lo
        // decide el UPDATE condicional: 0 filas = otro accept gano y todo revierte.
        tecnico.validarPuedeAceptarOrden();
        if (tecnicoRepository.ocuparSiDisponible(tecnico.getId()) == 0) {
            throw new TecnicoAsignadoException(tecnico.getNumeroIdentificacion());
        }

        historialRepository.append(OtEstadoHistorial.registrar(otId,
                CambioEstado.hacia(EstadoOt.BUSCANDO_TECNICO, EstadoOt.ASIGNADA, ActorOt.TECNICO, ahora)));

        Ot asignada = otRepository.buscarPorId(otId).orElseThrow(() -> new OtNoEncontradoException(otId));
        events.publishEvent(new OtAsignada(otId, tecnico.getId(), asignada.getClienteId()));
        return OtResponse.fromDomain(asignada);
    }
}
