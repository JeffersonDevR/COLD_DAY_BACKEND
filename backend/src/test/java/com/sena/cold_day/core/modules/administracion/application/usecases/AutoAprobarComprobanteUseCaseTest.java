package com.sena.cold_day.core.modules.administracion.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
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
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoLiquidacion;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.MedioPago;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.CategoriaServicio;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoOperativo;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoValidacion;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.usuarios.domain.repository.UsuarioRepository;
import com.sena.cold_day.core.shared.domain.ArchivoAdjunto;
import com.sena.cold_day.core.shared.domain.Point;

/** Aprobación automática de consignaciones (solo desarrollo, tras la bandera {@code app.consignacion.autoaprobar}). */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AutoAprobarComprobanteUseCaseTest {

    private static final Instant AHORA = Instant.parse("2026-09-14T10:00:00Z");

    @Mock LiquidacionRepository liquidaciones;
    @Mock TecnicoRepository tecnicos;
    @Mock UsuarioRepository usuarios;
    @Mock OtRepository ots;
    @Mock ApplicationEventPublisher events;

    private VerificarComprobanteUseCase verificar;

    @BeforeEach
    void setUp() {
        verificar = new VerificarComprobanteUseCase(liquidaciones, tecnicos, usuarios, ots, events,
                Clock.fixed(AHORA, ZoneOffset.UTC));
        when(liquidaciones.save(any(Liquidacion.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void banderaApagada_noHaceNada() {
        Tecnico tecnico = tecnico(EstadoOperativo.BLOQUEADO_POR_LIQUIDACION);
        Liquidacion liquidacion = enVerificacion(tecnico.getId());
        when(liquidaciones.buscarPorId(liquidacion.getId())).thenReturn(Optional.of(liquidacion));

        new AutoAprobarComprobanteUseCase(liquidaciones, verificar, false).aprobarSiCorresponde(liquidacion.getId());

        assertThat(liquidacion.getEstado()).isEqualTo(EstadoLiquidacion.EN_VERIFICACION);
        verify(liquidaciones, never()).save(any());
    }

    @Test
    void banderaEncendidaConArchivo_apruebaComoSistema_yDesbloqueaAlTecnico() {
        Tecnico tecnico = tecnico(EstadoOperativo.BLOQUEADO_POR_LIQUIDACION);
        Liquidacion liquidacion = enVerificacion(tecnico.getId());
        when(liquidaciones.buscarPorId(liquidacion.getId())).thenReturn(Optional.of(liquidacion));
        when(tecnicos.findByIdAndActivoTrue(tecnico.getId())).thenReturn(Optional.of(tecnico));
        when(liquidaciones.existeBloqueadoraPara(tecnico.getId())).thenReturn(false);

        new AutoAprobarComprobanteUseCase(liquidaciones, verificar, true).aprobarSiCorresponde(liquidacion.getId());

        assertThat(liquidacion.getEstado()).isEqualTo(EstadoLiquidacion.APROBADA);
        assertThat(liquidacion.getAprobadaPor()).isEqualTo("SISTEMA");
        assertThat(tecnico.getEstadoOperativo()).isEqualTo(EstadoOperativo.FUERA_DE_SERVICIO);
    }

    @Test
    void pendienteSinArchivo_noSeApruebaSola() {
        Liquidacion pendiente = Liquidacion.registrar(OtId.nueva(), TecnicoId.nueva(), new BigDecimal("100000.00"),
                MedioPago.EFECTIVO, new BigDecimal("0.15"), AHORA);
        when(liquidaciones.buscarPorId(pendiente.getId())).thenReturn(Optional.of(pendiente));

        new AutoAprobarComprobanteUseCase(liquidaciones, verificar, true).aprobarSiCorresponde(pendiente.getId());

        assertThat(pendiente.getEstado()).isEqualTo(EstadoLiquidacion.PENDIENTE_CONSIGNACION);
        verify(liquidaciones, never()).save(any());
    }

    @Test
    void yaNoEstaEnVerificacion_elHumanoGano_noHaceNada() {
        Tecnico tecnico = tecnico(EstadoOperativo.FUERA_DE_SERVICIO);
        Liquidacion liquidacion = enVerificacion(tecnico.getId());
        liquidacion.rechazar("No coincide", AHORA);
        when(liquidaciones.buscarPorId(liquidacion.getId())).thenReturn(Optional.of(liquidacion));

        new AutoAprobarComprobanteUseCase(liquidaciones, verificar, true).aprobarSiCorresponde(liquidacion.getId());

        assertThat(liquidacion.getEstado()).isEqualTo(EstadoLiquidacion.RECHAZADA);
        verify(liquidaciones, never()).save(any());
    }

    @Test
    void conflictoDeConcurrencia_noPropagaYElAdminConserva() {
        Tecnico tecnico = tecnico(EstadoOperativo.BLOQUEADO_POR_LIQUIDACION);
        Liquidacion liquidacion = enVerificacion(tecnico.getId());
        when(liquidaciones.buscarPorId(liquidacion.getId())).thenReturn(Optional.of(liquidacion));
        when(liquidaciones.save(any(Liquidacion.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException(Liquidacion.class, "id"));

        assertThatCode(() -> new AutoAprobarComprobanteUseCase(liquidaciones, verificar, true)
                .aprobarSiCorresponde(liquidacion.getId())).doesNotThrowAnyException();
    }

    @Test
    void revocada_elNuevoComprobanteQuedaParaRevisionHumana() {
        Tecnico tecnico = tecnico(EstadoOperativo.BLOQUEADO_POR_LIQUIDACION);
        Liquidacion liquidacion = enVerificacion(tecnico.getId());
        liquidacion.aprobarAutomaticamente(AHORA);
        liquidacion.revocar("No corresponde", AHORA);
        liquidacion.cargarComprobante("REF-2");
        when(liquidaciones.buscarPorId(liquidacion.getId())).thenReturn(Optional.of(liquidacion));

        new AutoAprobarComprobanteUseCase(liquidaciones, verificar, true).aprobarSiCorresponde(liquidacion.getId());

        assertThat(liquidacion.getEstado()).isEqualTo(EstadoLiquidacion.EN_VERIFICACION);
        verify(liquidaciones, never()).save(any());
    }

    @Test
    void liquidacionInexistente_noLanza() {
        LiquidacionId desconocida = LiquidacionId.nueva();
        when(liquidaciones.buscarPorId(desconocida)).thenReturn(Optional.empty());

        assertThatCode(() -> new AutoAprobarComprobanteUseCase(liquidaciones, verificar, true)
                .aprobarSiCorresponde(desconocida)).doesNotThrowAnyException();
    }

    private static Tecnico tecnico(EstadoOperativo estado) {
        return Tecnico.reconstituir(TecnicoId.nueva(), 7L, "1098765001",
                Set.of(CategoriaServicio.REFRIGERACION), estado, EstadoValidacion.APROBADO, null, Set.of(),
                true, new Point(7.8, -72.5), false, null);
    }

    private static Liquidacion enVerificacion(TecnicoId tecnicoId) {
        Liquidacion liquidacion = Liquidacion.registrar(OtId.nueva(), tecnicoId, new BigDecimal("100000.00"),
                MedioPago.EFECTIVO, new BigDecimal("0.15"), AHORA);
        liquidacion.adjuntarArchivo(new ArchivoAdjunto("comprobantes/x/a.jpg", "image/jpeg", Instant.EPOCH));
        liquidacion.cargarComprobante("REF-1");
        return liquidacion;
    }
}
