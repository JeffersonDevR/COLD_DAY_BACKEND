package com.sena.cold_day.core.modules.ot.application.usecases;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.clientes.domain.exception.ClienteNoEncontradoException;
import com.sena.cold_day.core.modules.clientes.domain.repository.ClienteRepository;
import com.sena.cold_day.core.modules.geolocalizacion.domain.repository.TecnicoDisponibilidadRepository;
import com.sena.cold_day.core.modules.geolocalizacion.domain.valueobjects.TecnicoCercano;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.entities.OfertaOt;
import com.sena.cold_day.core.modules.ot.domain.events.OfertaCreada;
import com.sena.cold_day.core.modules.ot.domain.repository.OfertaOtRepository;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.services.NotificacionPushPort;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.ActorOt;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;

/**
 * CU-08/RF-F1-09: starts dispatch for an urgent OT. From {@code SOLICITADA} it
 * advances to {@code BUSCANDO_TECNICO} with the initial 10 km / 60 s window and
 * broadcasts one pending offer per eligible technician in the current radius.
 * The same {@link #ofrecer(Ot, double, Instant)} primitive is reused by radius
 * escalation, so offer creation lives in one place — and so does the
 * {@link OfertaCreada} notification each technician's stream depends on.
 */
@Service
public class IniciarBusquedaTecnicoUseCase {

    /** Initial dispatch radius (RF-F1-07). */
    public static final double RADIO_INICIAL_KM = 10.0;

    /** Server-authoritative offer window (design D6). */
    static final Duration VENTANA_BUSQUEDA = Duration.ofSeconds(60);

    private final OtRepository otRepository;
    private final OfertaOtRepository ofertaRepository;
    private final TecnicoDisponibilidadRepository disponibilidadRepository;
    private final ClienteRepository clienteRepository;
    private final NotificacionPushPort notificacionPush;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public IniciarBusquedaTecnicoUseCase(OtRepository otRepository, OfertaOtRepository ofertaRepository,
            TecnicoDisponibilidadRepository disponibilidadRepository, ClienteRepository clienteRepository,
            NotificacionPushPort notificacionPush,
            ApplicationEventPublisher events, Clock clock) {
        this.otRepository = otRepository;
        this.ofertaRepository = ofertaRepository;
        this.disponibilidadRepository = disponibilidadRepository;
        this.clienteRepository = clienteRepository;
        this.notificacionPush = notificacionPush;
        this.events = events;
        this.clock = clock;
    }

    /**
     * Transitions the OT to {@code BUSCANDO_TECNICO} and broadcasts the initial
     * offers. Returns the persisted aggregate.
     */
    @Transactional
    public Ot iniciar(Ot ot) {
        Instant ahora = clock.instant();
        ot.iniciarBusqueda(RADIO_INICIAL_KM, ahora.plus(VENTANA_BUSQUEDA), ActorOt.CLIENTE, ahora);
        Ot guardada = otRepository.save(ot);
        ejecutarOferta(guardada, RADIO_INICIAL_KM, ahora);
        return guardada;
    }

    /**
     * Creates and notifies one pending offer per eligible technician within the
     * radius. Returns how many technicians were offered the order.
     */
    @Transactional
    public int ofrecer(Ot ot, double radioKm, Instant ahora) {
        return ejecutarOferta(ot, radioKm, ahora);
    }

    private int ejecutarOferta(Ot ot, double radioKm, Instant ahora) {
        // Nadie recibe su propia orden, aunque tenga perfil de cliente y de tecnico.
        // Sin cliente no se despacha: seria ofrecer a ciegas.
        Long solicitante = clienteRepository.buscarPorId(ot.getClienteId())
                .orElseThrow(() -> new ClienteNoEncontradoException(
                        "No existe el cliente de la orden: " + ot.getId().valor()))
                .getUsuarioId().valor();
        List<TecnicoCercano> disponibles = disponibilidadRepository.buscarDisponiblesEnRadio(
                ot.getUbicacion(), radioKm, Set.of(ot.getCategoriaServicio()),
                Tecnico.desdeVigenciaUbicacion(ahora), solicitante);
        for (TecnicoCercano cercano : disponibles) {
            OfertaOt oferta = OfertaOt.crear(ot.getId(), cercano.tecnicoId(), radioKm, ahora,
                    ahora.plus(VENTANA_BUSQUEDA));
            OfertaOt guardada = ofertaRepository.save(oferta);
            // The bridge to the technician stream: one event per technician so the
            // recipient is part of the event, which is what lets the SSE listener
            // key the stream by technician. Published after the offer is persisted;
            // the listener still fires only after the commit.
            events.publishEvent(new OfertaCreada(guardada.getOtId(), cercano.tecnicoId()));
            notificacionPush.notificarOferta(cercano.tecnicoId(), guardada, ot);
        }
        return disponibles.size();
    }
}
