package com.sena.cold_day.core.modules.ot.application.usecases;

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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sena.cold_day.core.modules.clientes.domain.valueobjects.ClienteId;
import com.sena.cold_day.core.modules.ot.application.dto.DiagnosticoRequest;
import com.sena.cold_day.core.modules.ot.application.dto.OtResponse;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.exception.PresupuestoRepuestosException;
import com.sena.cold_day.core.modules.ot.domain.exception.TecnicoNoAsignadoException;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.EstadoOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.proveedores.application.usecases.SolicitarInsumoUseCase;
import com.sena.cold_day.core.modules.proveedores.application.usecases.TotalRepuestosOtUseCase;
import com.sena.cold_day.core.modules.proveedores.domain.exception.RepuestosSinPrecioException;
import com.sena.cold_day.core.modules.proveedores.domain.valueobjects.InsumoLinea;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoOperativo;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.CategoriaServicio;
import com.sena.cold_day.core.shared.domain.Point;

/** El técnico completa el presupuesto cuando los proveedores ya pusieron precio. */
@ExtendWith(MockitoExtension.class)
class CompletarPresupuestoUseCaseTest {

    private static final Instant AHORA = Instant.parse("2026-09-14T10:00:00Z");
    private static final long USUARIO_ID = 7L;
    private static final UsuarioId PRINCIPAL = new UsuarioId(USUARIO_ID);

    @Mock OtRepository otRepository;
    @Mock TecnicoRepository tecnicoRepository;
    @Mock SolicitarInsumoUseCase solicitarInsumo;
    @Mock TotalRepuestosOtUseCase totalRepuestos;

    private CompletarPresupuestoUseCase useCase;
    private Tecnico tecnico;
    private Ot ot;

    @BeforeEach
    void setup() {
        Clock clock = Clock.fixed(AHORA, ZoneOffset.UTC);
        useCase = new CompletarPresupuestoUseCase(otRepository, tecnicoRepository, totalRepuestos, clock);
        tecnico = Tecnico.crear(USUARIO_ID, "123", Set.of(CategoriaServicio.REFRIGERACION), Set.of());
        tecnico.aprobarValidacion(LocalDate.of(2026, 1, 1));
        tecnico.cambiarEstado(EstadoOperativo.DISPONIBLE);
        ot = Ot.reconstituir(OtId.nueva(), ClienteId.nueva(), tecnico.getId(), CategoriaServicio.REFRIGERACION,
                "No enciende", List.of(), "Calle 1", new Point(4.6, -74.0), EstadoOt.EN_CAMINO, 10.0,
                AHORA.plusSeconds(60), AHORA, AHORA, null, null, null, null, null, null);
        org.mockito.Mockito.lenient().when(otRepository.buscarPorId(ot.getId())).thenReturn(Optional.of(ot));
        when(tecnicoRepository.findByUsuarioIdAndActivoTrue(USUARIO_ID)).thenReturn(Optional.of(tecnico));
    }

    private void diagnosticarConInsumosPendientes() {
        when(otRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        new RegistrarDiagnosticoUseCase(otRepository, tecnicoRepository, solicitarInsumo,
                Clock.fixed(AHORA, ZoneOffset.UTC)).registrar(PRINCIPAL, ot.getId(), new DiagnosticoRequest(
                        "Compresor", null, new BigDecimal("120000"), BigDecimal.ZERO,
                        List.of(new InsumoLinea("Filtro", 1)), true));
    }

    @Test
    void losRepuestosSonElPrecioDeLosProveedoresMasLosPropios() {
        diagnosticarConInsumosPendientes();
        when(totalRepuestos.total(ot.getId().valor())).thenReturn(new BigDecimal("65000"));

        OtResponse response = useCase.completar(PRINCIPAL, ot.getId(), new BigDecimal("5000"));

        assertThat(response.presupuesto().repuestosPendientes()).isFalse();
        assertThat(response.presupuesto().costoRepuestos()).isEqualByComparingTo("70000");
        assertThat(response.presupuesto().costoManoObra()).isEqualByComparingTo("120000");
    }

    @Test
    void siFaltaElPrecioDeUnProveedorNoSeCompletaNada() {
        diagnosticarConInsumosPendientes();
        when(totalRepuestos.total(ot.getId().valor())).thenThrow(new RepuestosSinPrecioException());
        var otId = ot.getId();

        assertThatThrownBy(() -> useCase.completar(PRINCIPAL, otId, null))
                .isInstanceOf(RepuestosSinPrecioException.class);
        assertThat(ot.getPresupuesto().repuestosPendientes()).isTrue();
    }

    @Test
    void sinRepuestosPendientesNoHayNadaQueCompletar() {
        when(otRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        new RegistrarDiagnosticoUseCase(otRepository, tecnicoRepository, solicitarInsumo,
                Clock.fixed(AHORA, ZoneOffset.UTC)).registrar(PRINCIPAL, ot.getId(),
                        new DiagnosticoRequest("Falla", null, BigDecimal.TEN, BigDecimal.ONE));
        var otId = ot.getId();

        assertThatThrownBy(() -> useCase.completar(PRINCIPAL, otId, null))
                .isInstanceOf(PresupuestoRepuestosException.class);
    }

    @Test
    void otroTecnicoNoPuedeCompletarlo() {
        Ot ajena = Ot.reconstituir(OtId.nueva(), ClienteId.nueva(), TecnicoId.nueva(),
                CategoriaServicio.REFRIGERACION, "No enciende", List.of(), "Calle 1", new Point(4.6, -74.0),
                EstadoOt.EN_DIAGNOSTICO, 10.0, AHORA.plusSeconds(60), AHORA, AHORA, null, null, null, null, null,
                null);
        when(otRepository.buscarPorId(ajena.getId())).thenReturn(Optional.of(ajena));
        var otId = ajena.getId();

        assertThatThrownBy(() -> useCase.completar(PRINCIPAL, otId, null))
                .isInstanceOf(TecnicoNoAsignadoException.class);
        verify(otRepository, never()).save(ajena);
    }
}
