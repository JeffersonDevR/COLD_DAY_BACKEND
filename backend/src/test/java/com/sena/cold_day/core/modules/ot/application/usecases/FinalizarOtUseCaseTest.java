package com.sena.cold_day.core.modules.ot.application.usecases;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoLiquidacion;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.MedioPago;
import com.sena.cold_day.core.modules.administracion.domain.events.LiquidacionRegistrada;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.Presupuesto;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import com.sena.cold_day.core.modules.clientes.domain.valueobjects.ClienteId;
import com.sena.cold_day.core.modules.maps.application.usecases.MapsUseCase;
import com.sena.cold_day.core.modules.ot.application.dto.OtResponse;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.events.OtFinalizada;
import com.sena.cold_day.core.modules.ot.domain.exception.OtNoEncontradoException;
import com.sena.cold_day.core.modules.ot.domain.exception.TecnicoNoAsignadoException;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.EstadoOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.TarifaFuente;
import com.sena.cold_day.core.modules.ot.infrastructure.config.TarifaProperties;
import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.repository.PagoRepository;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.CategoriaServicio;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoOperativo;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.domain.Point;

/**
 * RF-F1-10 finalization (task 7.7): the assigned technician finishes the repair,
 * the OT lands in FINALIZADA, the technician is released to DISPONIBLE and
 * {@link OtFinalizada} is published for tracking deactivation.
 */
@ExtendWith(MockitoExtension.class)
class FinalizarOtUseCaseTest {

    private static final Instant AHORA = Instant.parse("2026-09-14T10:00:00Z");
    private static final long USUARIO_ID = 7L;
    private static final UsuarioId PRINCIPAL = new UsuarioId(USUARIO_ID);

    @Mock OtRepository otRepository;
    @Mock TecnicoRepository tecnicoRepository;
    @Mock ApplicationEventPublisher events;
    @Mock MapsUseCase maps;
    @Mock LiquidacionRepository liquidaciones;
    @Mock PagoRepository pagos;
    @Mock com.sena.cold_day.core.modules.administracion.domain.repository.RepartoCobroRepository repartos;
    @Mock com.sena.cold_day.core.modules.proveedores.application.usecases.TotalRepuestosOtUseCase repuestos;

    private FinalizarOtUseCase useCase;

    @BeforeEach
    void setup() {
        useCase = useCaseConTarifa(new TarifaProperties(0, 0, 0, null, null, 0, 0, null));
        org.mockito.Mockito.lenient().when(repuestos.cobrados(any())).thenReturn(List.of());
    }

    private FinalizarOtUseCase useCaseConTarifa(TarifaProperties props) {
        return new FinalizarOtUseCase(otRepository, tecnicoRepository, events,
                Clock.fixed(AHORA, ZoneOffset.UTC), new EstimarTarifaUseCase(maps, props),
                liquidaciones, new BigDecimal("0.15"), reparto(new BigDecimal("0.15")), pagos);
    }

    private com.sena.cold_day.core.modules.administracion.application.usecases.RegistrarRepartoCobroUseCase reparto(
            BigDecimal porcentajeRepuestos) {
        return new com.sena.cold_day.core.modules.administracion.application.usecases.RegistrarRepartoCobroUseCase(
                repartos, repuestos, new com.sena.cold_day.core.modules.administracion.infrastructure.config
                        .ComisionesProperties(new BigDecimal("0.15"), porcentajeRepuestos));
    }

    @Test
    void laComisionDeRepuestosEsAparteYElRepartoQuedaRetenido() {
        useCase = new FinalizarOtUseCase(otRepository, tecnicoRepository, events,
                Clock.fixed(AHORA, ZoneOffset.UTC),
                new EstimarTarifaUseCase(maps, new TarifaProperties(0, 0, 0, null, null, 0, 0, null)),
                liquidaciones, new BigDecimal("0.15"), reparto(new BigDecimal("0.10")), pagos);
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otConPresupuesto(tecnico.getId());
        preparar(tecnico, ot);
        java.util.UUID proveedor = java.util.UUID.randomUUID();
        when(repuestos.cobrados(ot.getId().valor())).thenReturn(List.of(
                new com.sena.cold_day.core.modules.proveedores.application.usecases.TotalRepuestosOtUseCase
                        .RepuestoCobrado(proveedor, new BigDecimal("40000"))));
        when(liquidaciones.buscarPorOt(ot.getId())).thenReturn(Optional.empty());
        when(liquidaciones.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        useCase.finalizar(PRINCIPAL, ot.getId(), MedioPago.TRANSFERENCIA);

        // Mano de obra 150000 + visita 30000 al 15 % = 27000; proveedor 40000 al 10 % = 4000;
        // repuestos propios 10000 al 10 % = 1000.
        ArgumentCaptor<Liquidacion> captor = ArgumentCaptor.forClass(Liquidacion.class);
        verify(liquidaciones).save(captor.capture());
        assertThat(captor.getValue().getMontoCobrado()).isEqualByComparingTo("230000");
        assertThat(captor.getValue().getValorComision()).isEqualByComparingTo("32000");
        ArgumentCaptor<com.sena.cold_day.core.modules.administracion.domain.aggregates.RepartoCobro> reparto =
                ArgumentCaptor.forClass(com.sena.cold_day.core.modules.administracion.domain.aggregates.RepartoCobro.class);
        verify(repartos).guardar(reparto.capture());
        assertThat(reparto.getValue().getLineas()).anySatisfy(linea -> {
            assertThat(linea.beneficiarioId()).isEqualTo(proveedor);
            assertThat(linea.neto()).isEqualByComparingTo("36000");
        });
    }

    @Test
    void finalizarCompletesTheOrderPublishesTheEventAndReleasesTheTechnician() {
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otEnReparacion(tecnico.getId());
        when(otRepository.buscarPorId(ot.getId())).thenReturn(Optional.of(ot));
        when(tecnicoRepository.findByUsuarioIdAndActivoTrue(USUARIO_ID)).thenReturn(Optional.of(tecnico));
        when(otRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        OtResponse response = useCase.finalizar(PRINCIPAL, ot.getId());

        assertThat(response.estado()).isEqualTo(EstadoOt.FINALIZADA);
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.DISPONIBLE);

        ArgumentCaptor<OtFinalizada> captor = ArgumentCaptor.forClass(OtFinalizada.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().tecnicoAsignado()).contains(tecnico.getId());
    }

    @Test
    void finalizarRejectsANonAssignedTechnician() {
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otEnReparacion(TecnicoId.nueva());
        when(otRepository.buscarPorId(ot.getId())).thenReturn(Optional.of(ot));
        when(tecnicoRepository.findByUsuarioIdAndActivoTrue(USUARIO_ID)).thenReturn(Optional.of(tecnico));
        var otId = ot.getId();

        assertThatThrownBy(() -> useCase.finalizar(PRINCIPAL, otId))
                .isInstanceOf(TecnicoNoAsignadoException.class);

        verify(otRepository, never()).save(any());
        verify(events, never()).publishEvent(any());
        assertThat(ot.getEstado()).isEqualTo(EstadoOt.EN_REPARACION);
    }

    @Test
    void finalizarRejectsAnUnknownOrder() {
        OtId desconocida = OtId.nueva();
        when(otRepository.buscarPorId(desconocida)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.finalizar(PRINCIPAL, desconocida))
                .isInstanceOf(OtNoEncontradoException.class);
    }

    @Test
    void finalizarPersisteLaTarifaAutoritativaConSuDistanciaYFuente() {
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otEnReparacion(tecnico.getId());
        when(otRepository.buscarPorId(ot.getId())).thenReturn(Optional.of(ot));
        when(tecnicoRepository.findByUsuarioIdAndActivoTrue(USUARIO_ID)).thenReturn(Optional.of(tecnico));
        when(otRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        OtResponse response = useCase.finalizar(PRINCIPAL, ot.getId());

        assertThat(response.estado()).isEqualTo(EstadoOt.FINALIZADA);
        assertThat(response.tarifaVisita()).isEqualByComparingTo("30000");
        assertThat(ot.getDistanciaKm()).isZero();
        assertThat(ot.getTarifaFuente()).isEqualTo(TarifaFuente.LINEAL);
    }

    @Test
    void unaConfiguracionDistintaCambiaLaTarifaPersistidaSinTocarElEsquema() {
        TarifaProperties props = new TarifaProperties(45000, 8, 30, new BigDecimal("80000"),
                new BigDecimal("100"), 7.8939, -72.5078, null);
        FinalizarOtUseCase useCaseConfigurado = useCaseConTarifa(props);
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otEnReparacion(tecnico.getId());
        when(otRepository.buscarPorId(ot.getId())).thenReturn(Optional.of(ot));
        when(tecnicoRepository.findByUsuarioIdAndActivoTrue(USUARIO_ID)).thenReturn(Optional.of(tecnico));
        when(otRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        OtResponse response = useCaseConfigurado.finalizar(PRINCIPAL, ot.getId());

        assertThat(response.tarifaVisita()).isEqualByComparingTo("45000");
    }

    /**
     * tar.R6 guard: a location-less OT (legacy row) has no destination to price,
     * so finalization persists no tariff, distance or source and never fails.
     */
    @Test
    void finalizarSinUbicacionNoPersisteTarifaYNoFalla() {
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otEnReparacionSinUbicacion(tecnico.getId());
        when(otRepository.buscarPorId(ot.getId())).thenReturn(Optional.of(ot));
        when(tecnicoRepository.findByUsuarioIdAndActivoTrue(USUARIO_ID)).thenReturn(Optional.of(tecnico));
        when(otRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        OtResponse response = useCase.finalizar(PRINCIPAL, ot.getId());

        assertThat(response.estado()).isEqualTo(EstadoOt.FINALIZADA);
        assertThat(response.tarifaVisita()).isNull();
        assertThat(ot.getDistanciaKm()).isNull();
        assertThat(ot.getTarifaFuente()).isNull();
    }

    /** Consignacion revocada mientras estaba OCUPADO: al cerrar queda bloqueado aunque no haya cobro nuevo. */
    @Test
    void finalizarConDeudaPendienteBloqueaAunqueNoHayaCobroNuevo() {
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otEnReparacion(tecnico.getId());
        preparar(tecnico, ot);
        when(liquidaciones.existeBloqueadoraPara(tecnico.getId())).thenReturn(true);

        useCase.finalizar(PRINCIPAL, ot.getId());

        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.BLOQUEADO_POR_LIQUIDACION);
    }

    /** Saldo pagado en linea: la plataforma ya tiene el dinero, el tecnico no debe nada ni se bloquea. */
    @Test
    void conElSaldoPagadoEnLineaLaComisionQuedaSaldadaYNoBloquea() {
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otConPresupuesto(tecnico.getId());
        preparar(tecnico, ot);
        when(liquidaciones.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(pagos.buscarPorOt(ot.getId().valor())).thenReturn(List.of(pago(ot, TipoPago.SALDO, "230000", true)));

        useCase.finalizar(PRINCIPAL, ot.getId(), MedioPago.EFECTIVO);

        Liquidacion liquidacion = liquidacionGuardada();
        assertThat(liquidacion.getEstado()).isEqualTo(EstadoLiquidacion.APROBADA);
        assertThat(liquidacion.getAprobadaPor()).isEqualTo("PASARELA");
        assertThat(liquidacion.getMontoCobrado()).isEqualByComparingTo("230000");
        assertThat(liquidacion.getValorComision()).isEqualByComparingTo("34500");
        assertThat(liquidacion.getMedioPago()).isEqualTo(MedioPago.TRANSFERENCIA);
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.DISPONIBLE);
    }

    /** Visita en linea y resto en efectivo: solo se debe comision por lo que recibio el tecnico. */
    @Test
    void conLaVisitaPagadaEnLineaLaComisionEsSoloDelResto() {
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otConPresupuesto(tecnico.getId());
        preparar(tecnico, ot);
        when(liquidaciones.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(pagos.buscarPorOt(ot.getId().valor())).thenReturn(List.of(pago(ot, TipoPago.VISITA, "30000", true)));

        useCase.finalizar(PRINCIPAL, ot.getId(), MedioPago.EFECTIVO);

        Liquidacion liquidacion = liquidacionGuardada();
        assertThat(liquidacion.getMontoCobrado()).isEqualByComparingTo("200000");
        assertThat(liquidacion.getValorComision()).isEqualByComparingTo("30000");
        assertThat(liquidacion.getEstado()).isEqualTo(EstadoLiquidacion.PENDIENTE_CONSIGNACION);
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.BLOQUEADO_POR_LIQUIDACION);
    }

    @Test
    void unPagoEnLineaSinAprobarNoCambiaLaComision() {
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otConPresupuesto(tecnico.getId());
        preparar(tecnico, ot);
        when(liquidaciones.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(pagos.buscarPorOt(ot.getId().valor())).thenReturn(List.of(pago(ot, TipoPago.SALDO, "230000", false)));

        useCase.finalizar(PRINCIPAL, ot.getId(), MedioPago.EFECTIVO);

        assertThat(liquidacionGuardada().getValorComision()).isEqualByComparingTo("34500");
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.BLOQUEADO_POR_LIQUIDACION);
    }

    private Liquidacion liquidacionGuardada() {
        ArgumentCaptor<Liquidacion> captor = ArgumentCaptor.forClass(Liquidacion.class);
        verify(liquidaciones).save(captor.capture());
        return captor.getValue();
    }

    private static Pago pago(Ot ot, TipoPago tipo, String monto, boolean aprobado) {
        Pago pago = Pago.iniciar(ot.getId().valor(), tipo, "WOMPI", "idem-" + tipo, new BigDecimal(monto), AHORA);
        if (aprobado) {
            pago.aprobar(AHORA);
        }
        return pago;
    }

    @Test
    void finalizarRegistraLaComisionSobrePresupuestoMasVisitaYBloquea() {
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otConPresupuesto(tecnico.getId());
        preparar(tecnico, ot);
        when(liquidaciones.buscarPorOt(ot.getId())).thenReturn(Optional.empty());
        when(liquidaciones.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        useCase.finalizar(PRINCIPAL, ot.getId(), MedioPago.TRANSFERENCIA);

        ArgumentCaptor<Liquidacion> captor = ArgumentCaptor.forClass(Liquidacion.class);
        verify(liquidaciones).save(captor.capture());
        Liquidacion liquidacion = captor.getValue();
        assertThat(liquidacion.getMontoCobrado()).isEqualByComparingTo("230000");
        assertThat(liquidacion.getValorComision()).isEqualByComparingTo("34500");
        assertThat(liquidacion.getMedioPago()).isEqualTo(MedioPago.TRANSFERENCIA);
        assertThat(liquidacion.getEstado()).isEqualTo(EstadoLiquidacion.PENDIENTE_CONSIGNACION);
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.BLOQUEADO_POR_LIQUIDACION);
        verify(events).publishEvent(any(LiquidacionRegistrada.class));
    }

    @Test
    void sinMedioDePagoSeRegistraComoEfectivo() {
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otConPresupuesto(tecnico.getId());
        preparar(tecnico, ot);
        when(liquidaciones.buscarPorOt(ot.getId())).thenReturn(Optional.empty());
        when(liquidaciones.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        useCase.finalizar(PRINCIPAL, ot.getId());

        ArgumentCaptor<Liquidacion> captor = ArgumentCaptor.forClass(Liquidacion.class);
        verify(liquidaciones).save(captor.capture());
        assertThat(captor.getValue().getMedioPago()).isEqualTo(MedioPago.EFECTIVO);
    }

    @Test
    void conLiquidacionPreviaNoSeDuplica() {
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otConPresupuesto(tecnico.getId());
        preparar(tecnico, ot);
        Liquidacion previa = Liquidacion.registrar(ot.getId(), tecnico.getId(), BigDecimal.TEN,
                MedioPago.EFECTIVO, new BigDecimal("0.15"), AHORA);
        when(liquidaciones.buscarPorOt(ot.getId())).thenReturn(Optional.of(previa));

        useCase.finalizar(PRINCIPAL, ot.getId(), MedioPago.EFECTIVO);

        verify(liquidaciones, never()).save(any());
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.DISPONIBLE);
    }

    @Test
    void sinPresupuestoNoHayLiquidacionNiBloqueo() {
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otEnReparacion(tecnico.getId());
        preparar(tecnico, ot);

        useCase.finalizar(PRINCIPAL, ot.getId(), MedioPago.EFECTIVO);

        verify(liquidaciones, never()).save(any());
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.DISPONIBLE);
    }

    @Test
    void unTecnicoSuspendidoAMitadDeLaOrdenIgualPuedeCerrarla() {
        Tecnico tecnico = tecnicoOcupado();
        Ot ot = otConPresupuesto(tecnico.getId());
        tecnico.rechazarValidacion("documentos vencidos");
        preparar(tecnico, ot);
        when(liquidaciones.buscarPorOt(ot.getId())).thenReturn(Optional.empty());
        when(liquidaciones.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        OtResponse response = useCase.finalizar(PRINCIPAL, ot.getId(), MedioPago.EFECTIVO);

        assertThat(response.estado()).isEqualTo(EstadoOt.FINALIZADA);
        verify(liquidaciones).save(any());
    }

    private void preparar(Tecnico tecnico, Ot ot) {
        when(otRepository.buscarPorId(ot.getId())).thenReturn(Optional.of(ot));
        when(tecnicoRepository.findByUsuarioIdAndActivoTrue(USUARIO_ID)).thenReturn(Optional.of(tecnico));
        when(otRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private Ot otConPresupuesto(TecnicoId tecnicoId) {
        return Ot.reconstituir(OtId.nueva(), ClienteId.nueva(), tecnicoId, CategoriaServicio.REFRIGERACION,
                "No enciende", List.of(), "Calle 1", new Point(7.8939, -72.5078), EstadoOt.EN_REPARACION,
                10.0, AHORA.plusSeconds(60), AHORA, AHORA, null, null, null, null, null,
                new Presupuesto(new BigDecimal("150000"), new BigDecimal("50000"), AHORA));
    }

    private Tecnico tecnicoOcupado() {
        Tecnico tecnico = Tecnico.crear(USUARIO_ID, "123", Set.of(CategoriaServicio.REFRIGERACION), Set.of());
        tecnico.aprobarValidacion(LocalDate.of(2026, 1, 1));
        tecnico.cambiarEstado(EstadoOperativo.DISPONIBLE);
        tecnico.aceptarOrden();
        return tecnico;
    }

    private Ot otEnReparacion(TecnicoId tecnicoId) {
        return Ot.reconstituir(OtId.nueva(), ClienteId.nueva(), tecnicoId, CategoriaServicio.REFRIGERACION,
                "No enciende", List.of(), "Calle 1", new Point(7.8939, -72.5078), EstadoOt.EN_REPARACION,
                10.0, AHORA.plusSeconds(60), AHORA, AHORA, null, null, null, null, null, null);
    }

    private Ot otEnReparacionSinUbicacion(TecnicoId tecnicoId) {
        return Ot.reconstituir(OtId.nueva(), ClienteId.nueva(), tecnicoId, CategoriaServicio.REFRIGERACION,
                "No enciende", List.of(), "Calle 1", null, EstadoOt.EN_REPARACION,
                10.0, AHORA.plusSeconds(60), AHORA, AHORA, null, null, null, null, null, null);
    }
}
