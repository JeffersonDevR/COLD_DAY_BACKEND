package com.sena.cold_day.core.modules.ot.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import com.sena.cold_day.core.modules.clientes.domain.aggregates.Cliente;
import com.sena.cold_day.core.modules.clientes.domain.repository.ClienteRepository;
import com.sena.cold_day.core.modules.clientes.domain.valueobjects.ClienteId;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.events.OtVisitaPagada;
import com.sena.cold_day.core.modules.ot.domain.exception.PagoVisitaInvalidoException;
import com.sena.cold_day.core.modules.pagos.domain.services.PasarelaPagoPort;
import com.sena.cold_day.core.modules.ot.domain.repository.OfertaOtRepository;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.ActorOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.EstadoOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.MotivoCancelacion;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.TarifaFuente;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.TarifaEstimada;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.CategoriaServicio;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.domain.Point;

@ExtendWith(MockitoExtension.class)
class PagarVisitaUseCaseTest {

    private static final Instant AHORA = Instant.parse("2026-09-25T10:00:00Z");

    @Mock ClienteRepository clienteRepository;
    @Mock OtRepository otRepository;
    @Mock OfertaOtRepository ofertaRepository;
    @Mock IniciarBusquedaTecnicoUseCase iniciarBusqueda;
    @Mock EstimarTarifaUseCase estimarTarifa;
    @Mock ApplicationEventPublisher events;
    @Mock PasarelaPagoPort pasarela;
    @Mock Cliente cliente;

    private PagarVisitaUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new PagarVisitaUseCase(clienteRepository, otRepository, ofertaRepository,
                iniciarBusqueda, estimarTarifa, events, Clock.fixed(AHORA, ZoneOffset.UTC), pasarela);
    }

    @Test
    void conPasarelaWompiRechazaElPagoDirectoSinTocarLaOt() {
        UsuarioId usuarioId = new UsuarioId(7L);
        OtId otId = OtId.nueva();
        when(pasarela.nombreProveedor()).thenReturn("WOMPI");

        assertThatThrownBy(() -> useCase.pagar(usuarioId, otId, "EFECTIVO"))
                .isInstanceOf(PagoVisitaInvalidoException.class);

        verify(otRepository, never()).buscarPorId(any());
        verify(otRepository, never()).save(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void registraElPagoYSoloDespuesIniciaLaBroadcast() {
        UsuarioId usuarioId = new UsuarioId(7L);
        Ot ot = Ot.crear(com.sena.cold_day.core.modules.clientes.domain.valueobjects.ClienteId.nueva(),
                CategoriaServicio.REFRIGERACION, "No enciende", List.of(), "Calle 1",
                new Point(7.89, -72.49), AHORA);
        ot.registrarTarifaVisita(new java.math.BigDecimal("30000"), 2.5, TarifaFuente.LINEAL, AHORA);

        when(clienteRepository.findByUsuarioId(usuarioId)).thenReturn(Optional.of(cliente));
        when(cliente.getId()).thenReturn(ot.getClienteId());
        when(otRepository.buscarPorId(ot.getId())).thenReturn(Optional.of(ot));
        when(iniciarBusqueda.iniciar(ot)).thenAnswer(invocation -> {
            ot.iniciarBusqueda(10.0, AHORA.plusSeconds(60), ActorOt.CLIENTE, AHORA);
            return ot;
        });

        var resultado = useCase.pagar(usuarioId, ot.getId(), "TARJETA");

        assertThat(resultado.estado()).isEqualTo(EstadoOt.BUSCANDO_TECNICO);
        assertThat(resultado.visitaPagada()).isTrue();
        assertThat(resultado.medioPagoVisita()).isEqualTo("TARJETA");
        verify(iniciarBusqueda).iniciar(ot);
    }

    @Test
    void reabreElDespachoDeUnaOtCanceladaPorRechazoTrasCobrarLaVisita() {
        UsuarioId usuarioId = new UsuarioId(9L);
        Ot ot = Ot.crear(ClienteId.nueva(), CategoriaServicio.REFRIGERACION, "No enciende", List.of(),
                "Calle 1", new Point(7.89, -72.49), AHORA);
        ot.iniciarBusqueda(10.0, AHORA.plusSeconds(60), ActorOt.CLIENTE, AHORA);
        ot.cancelar(ActorOt.CLIENTE, MotivoCancelacion.RECHAZO_PRESUPUESTO, "Presupuesto alto",
                AHORA.plusSeconds(10), null);

        when(clienteRepository.findByUsuarioId(usuarioId)).thenReturn(Optional.of(cliente));
        when(cliente.getId()).thenReturn(ot.getClienteId());
        when(otRepository.buscarPorId(ot.getId())).thenReturn(Optional.of(ot));
        when(otRepository.save(ot)).thenReturn(ot);

        var resultado = useCase.pagar(usuarioId, ot.getId(), "NEQUI");

        assertThat(resultado.estado()).isEqualTo(EstadoOt.BUSCANDO_TECNICO);
        assertThat(resultado.visitaPagada()).isTrue();
        assertThat(ot.getMotivoCancelacion()).isNull();
        // La reapertura no puede tomar el camino generico: reusa el primitivo
        // de oferta con el radio inicial para reabrir la ventana de despacho.
        verify(iniciarBusqueda).ofrecer(ot, IniciarBusquedaTecnicoUseCase.RADIO_INICIAL_KM, AHORA);
        verify(iniciarBusqueda, never()).iniciar(ot);
    }

    @Test
    void expiraLasOfertasPendientesAntesDeReofrecerAlReabrirElDespacho() {
        UsuarioId usuarioId = new UsuarioId(11L);
        Ot ot = Ot.crear(ClienteId.nueva(), CategoriaServicio.REFRIGERACION, "No enciende", List.of(),
                "Calle 1", new Point(7.89, -72.49), AHORA);
        ot.iniciarBusqueda(10.0, AHORA.plusSeconds(60), ActorOt.CLIENTE, AHORA);
        ot.cancelar(ActorOt.CLIENTE, MotivoCancelacion.RECHAZO_PRESUPUESTO, "Presupuesto alto",
                AHORA.plusSeconds(10), null);

        when(clienteRepository.findByUsuarioId(usuarioId)).thenReturn(Optional.of(cliente));
        when(cliente.getId()).thenReturn(ot.getClienteId());
        when(otRepository.buscarPorId(ot.getId())).thenReturn(Optional.of(ot));
        when(otRepository.save(ot)).thenReturn(ot);

        useCase.pagar(usuarioId, ot.getId(), "NEQUI");

        // La oferta vieja debe cerrarse ANTES de re-ofertar; si no, el mismo
        // tecnico acumula dos PENDIENTE para la misma OT (bug F2).
        InOrder orden = inOrder(ofertaRepository, iniciarBusqueda);
        orden.verify(ofertaRepository).expirarDe(ot.getId(), AHORA);
        orden.verify(iniciarBusqueda).ofrecer(ot, IniciarBusquedaTecnicoUseCase.RADIO_INICIAL_KM, AHORA);
    }

    @Test
    void registraElPagoDeUnaOtAsignadaSinCambiarDeEstado() {
        // WS5: el cliente puede pagar la visita mientras la OT esta ASIGNADA.
        // El pago solo queda registrado; el estado NO cambia (la OT sigue
        // asignada) y el tecnico ya puede iniciar el desplazamiento.
        UsuarioId usuarioId = new UsuarioId(13L);
        Ot ot = Ot.reconstituir(OtId.nueva(), ClienteId.nueva(), TecnicoId.nueva(),
                CategoriaServicio.REFRIGERACION, "No enciende", List.of(), "Calle 1",
                new Point(7.89, -72.49), EstadoOt.ASIGNADA, 10.0, AHORA.plusSeconds(60), AHORA, AHORA,
                null, null, null, null, null, null);

        when(clienteRepository.findByUsuarioId(usuarioId)).thenReturn(Optional.of(cliente));
        when(cliente.getId()).thenReturn(ot.getClienteId());
        when(otRepository.buscarPorId(ot.getId())).thenReturn(Optional.of(ot));
        when(otRepository.save(ot)).thenReturn(ot);

        var resultado = useCase.pagar(usuarioId, ot.getId(), "PSE");

        assertThat(resultado.estado()).isEqualTo(EstadoOt.ASIGNADA);
        assertThat(resultado.visitaPagada()).isTrue();
        assertThat(resultado.medioPagoVisita()).isEqualTo("PSE");
        verify(iniciarBusqueda, never()).iniciar(ot);
        verify(iniciarBusqueda, never()).ofrecer(ot, IniciarBusquedaTecnicoUseCase.RADIO_INICIAL_KM, AHORA);
    }

    @Test
    void laTarifaQuedaFijaDesdeQueElClientePagaLaVisita() {
        UsuarioId usuarioId = new UsuarioId(15L);
        Ot ot = Ot.reconstituir(OtId.nueva(), ClienteId.nueva(), TecnicoId.nueva(),
                CategoriaServicio.REFRIGERACION, "No enciende", List.of(), "Calle 1",
                new Point(7.89, -72.49), EstadoOt.ASIGNADA, 10.0, AHORA.plusSeconds(60), AHORA, AHORA,
                null, null, null, null, null, null);

        when(clienteRepository.findByUsuarioId(usuarioId)).thenReturn(Optional.of(cliente));
        when(cliente.getId()).thenReturn(ot.getClienteId());
        when(otRepository.buscarPorId(ot.getId())).thenReturn(Optional.of(ot));
        when(otRepository.save(ot)).thenReturn(ot);
        when(estimarTarifa.estimarPara(ot.getUbicacion())).thenReturn(Optional.of(
                new TarifaEstimada(2.5, TarifaFuente.LINEAL, 1, new java.math.BigDecimal("30000"), false)));

        var resultado = useCase.pagar(usuarioId, ot.getId(), "EFECTIVO");

        assertThat(resultado.tarifaVisita()).isEqualByComparingTo("30000");
        // Ni el recalculo del cierre ni una cancelacion cambian lo que ya se pago.
        ot.registrarTarifaVisita(new java.math.BigDecimal("45000"), 6.0, TarifaFuente.ROAD, AHORA);
        ot.cancelar(ActorOt.CLIENTE, MotivoCancelacion.RECHAZO_PRESUPUESTO, "Muy caro", AHORA, null);
        assertThat(ot.getTarifaVisita()).isEqualByComparingTo("30000");
    }

    /**
     * The payment of an assigned order does not change its state, so the drain
     * loop of the repository stays silent and nobody would learn that the
     * client paid. The dedicated event is what carries the fact to the
     * technician.
     */
    @Test
    void publicaElEventoDelPagoDeLaVisita() {
        UsuarioId usuarioId = new UsuarioId(17L);
        Ot ot = Ot.reconstituir(OtId.nueva(), ClienteId.nueva(), TecnicoId.nueva(),
                CategoriaServicio.REFRIGERACION, "No enciende", List.of(), "Calle 1",
                new Point(7.89, -72.49), EstadoOt.ASIGNADA, 10.0, AHORA.plusSeconds(60), AHORA, AHORA,
                null, null, null, null, null, null);

        when(clienteRepository.findByUsuarioId(usuarioId)).thenReturn(Optional.of(cliente));
        when(cliente.getId()).thenReturn(ot.getClienteId());
        when(otRepository.buscarPorId(ot.getId())).thenReturn(Optional.of(ot));
        when(otRepository.save(ot)).thenReturn(ot);

        useCase.pagar(usuarioId, ot.getId(), "NEQUI");

        ArgumentCaptor<OtVisitaPagada> evento = ArgumentCaptor.forClass(OtVisitaPagada.class);
        verify(events).publishEvent(evento.capture());
        assertThat(evento.getValue().otId()).isEqualTo(ot.getId());
        assertThat(evento.getValue().estado()).isEqualTo(EstadoOt.ASIGNADA);
        assertThat(evento.getValue().visitaPagadaEn()).isEqualTo(AHORA);
    }
}
