package com.sena.cold_day.core.modules.administracion.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.events.LiquidacionRechazada;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoLiquidacion;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.MedioPago;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.CategoriaServicio;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoOperativo;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoValidacion;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.shared.domain.ArchivoAdjunto;
import com.sena.cold_day.core.shared.domain.Point;

/** Admin/Contable retiran una aprobación y el técnico vuelve a quedar bloqueado. */
@ExtendWith(MockitoExtension.class)
class RevocarAprobacionUseCaseTest {

    private static final Instant AHORA = Instant.parse("2026-09-14T10:00:00Z");

    @Mock LiquidacionRepository liquidaciones;
    @Mock TecnicoRepository tecnicos;
    @Mock OtRepository ots;
    @Mock ApplicationEventPublisher events;

    private RevocarAprobacionUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new RevocarAprobacionUseCase(liquidaciones, tecnicos, ots, events,
                Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    @Test
    void aprobada_quedaRechazada_bloqueaAlTecnicoYAvisa() {
        Tecnico tecnico = tecnico(EstadoOperativo.DISPONIBLE);
        Liquidacion liquidacion = aprobada(tecnico);

        useCase.revocar(liquidacion.getId(), "No corresponde");

        assertThat(liquidacion.getEstado()).isEqualTo(EstadoLiquidacion.RECHAZADA);
        assertThat(liquidacion.getAprobadaPor()).isEqualTo("REVOCADA");
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.BLOQUEADO_POR_LIQUIDACION);
        verify(tecnicos).save(tecnico);
        verify(events).publishEvent(new LiquidacionRechazada(liquidacion.getId(), "No corresponde"));
    }

    @Test
    void tecnicoConOrdenEnCurso_noSeInterrumpe() {
        Tecnico tecnico = tecnico(EstadoOperativo.OCUPADO);
        Liquidacion liquidacion = aprobada(tecnico);

        useCase.revocar(liquidacion.getId(), "No corresponde");

        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.OCUPADO);
        verify(tecnicos, never()).save(any());
    }

    @Test
    void noAprobada_lanzaYNoGuarda() {
        Liquidacion pendiente = Liquidacion.registrar(OtId.nueva(), TecnicoId.nueva(), new BigDecimal("100000.00"),
                MedioPago.EFECTIVO, new BigDecimal("0.15"), AHORA);
        when(liquidaciones.buscarPorId(pendiente.getId())).thenReturn(Optional.of(pendiente));

        assertThatThrownBy(() -> useCase.revocar(pendiente.getId(), "x")).isInstanceOf(IllegalStateException.class);

        verify(liquidaciones, never()).save(any());
    }

    private Liquidacion aprobada(Tecnico tecnico) {
        Liquidacion liquidacion = Liquidacion.registrar(OtId.nueva(), tecnico.getId(), new BigDecimal("100000.00"),
                MedioPago.EFECTIVO, new BigDecimal("0.15"), AHORA);
        liquidacion.adjuntarArchivo(new ArchivoAdjunto("comprobantes/x/a.jpg", "image/jpeg", Instant.EPOCH));
        liquidacion.cargarComprobante("REF-1");
        liquidacion.aprobarAutomaticamente(AHORA);
        when(liquidaciones.buscarPorId(liquidacion.getId())).thenReturn(Optional.of(liquidacion));
        when(liquidaciones.save(any(Liquidacion.class))).thenAnswer(i -> i.getArgument(0));
        when(tecnicos.findByIdAndActivoTrue(tecnico.getId())).thenReturn(Optional.of(tecnico));
        return liquidacion;
    }

    private static Tecnico tecnico(EstadoOperativo estado) {
        return Tecnico.reconstituir(TecnicoId.nueva(), 7L, "1098765001",
                Set.of(CategoriaServicio.REFRIGERACION), estado, EstadoValidacion.APROBADO, null, Set.of(),
                true, new Point(7.8, -72.5), false, null);
    }
}
