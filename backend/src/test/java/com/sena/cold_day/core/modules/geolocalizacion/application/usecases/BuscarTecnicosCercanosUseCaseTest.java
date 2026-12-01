package com.sena.cold_day.core.modules.geolocalizacion.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.sena.cold_day.core.modules.geolocalizacion.domain.repository.TecnicoDisponibilidadRepository;
import com.sena.cold_day.core.modules.geolocalizacion.domain.valueobjects.TecnicoCercano;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.CategoriaServicio;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoOperativo;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoValidacion;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.usuarios.domain.aggregates.Usuario;
import com.sena.cold_day.core.modules.usuarios.domain.repository.UsuarioRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.domain.Point;

/** Radar of available technicians within a radius (RF-F1-04, RF-F1-07). */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BuscarTecnicosCercanosUseCaseTest {

    @Mock TecnicoDisponibilidadRepository disponibilidadRepository;
    @Mock TecnicoRepository tecnicoRepository;
    @Mock UsuarioRepository usuarioRepository;

    private static final Instant AHORA = Instant.parse("2026-01-01T10:00:00Z");

    private BuscarTecnicosCercanosUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new BuscarTecnicosCercanosUseCase(disponibilidadRepository, tecnicoRepository,
                usuarioRepository, Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    /**
     * The radar delegates freshness to the port: it must ask for positions
     * stored since {@code ahora - UBICACION_VIGENCIA}, never for any position.
     */
    @Test
    void pasaElUsuarioAExcluir() {
        useCase.buscar(new Point(7.8, -72.5), 5.0, Set.of(), 7L);

        verify(disponibilidadRepository).buscarDisponiblesEnRadio(new Point(7.8, -72.5), 5.0, Set.of(),
                Tecnico.desdeVigenciaUbicacion(AHORA), 7L);
    }

    @Test
    void buscaConLaMarcaDeVigenciaDelDominio() {
        when(disponibilidadRepository.buscarDisponiblesEnRadio(any(), anyDouble(), any(), any(), any()))
                .thenReturn(List.of());

        useCase.buscar(new Point(7.8, -72.5), 5.0, Set.of(CategoriaServicio.REFRIGERACION), null);

        verify(disponibilidadRepository).buscarDisponiblesEnRadio(new Point(7.8, -72.5), 5.0,
                Set.of(CategoriaServicio.REFRIGERACION), Tecnico.desdeVigenciaUbicacion(AHORA), null);
    }

    @Test
    void buscarEnrichesAvailableTechniciansWithContactData() {
        TecnicoId tecnicoId = TecnicoId.nueva();
        when(disponibilidadRepository.buscarDisponiblesEnRadio(any(), anyDouble(), any(), any(), any()))
                .thenReturn(List.of(new TecnicoCercano(tecnicoId, 2.5)));
        // El enriquecimiento va por lote: una query de perfiles y otra de usuarios.
        when(tecnicoRepository.buscarPorIds(any())).thenReturn(List.of(tecnico(tecnicoId, 7L)));
        when(usuarioRepository.buscarPorIds(any())).thenReturn(List.of(usuario(7L, "Luis")));

        var response = useCase.buscar(new Point(7.8, -72.5), 5.0, Set.of(CategoriaServicio.REFRIGERACION), null);

        assertThat(response).hasSize(1);
        assertThat(response.get(0).nombre()).isEqualTo("Luis");
        assertThat(response.get(0).telefono()).isEqualTo("3001234567");
        assertThat(response.get(0).distanciaKm()).isEqualTo(2.5);
        assertThat(response.get(0).disponible()).isTrue();
    }

    @Test
    void buscarFallsBackToAPlaceholderNameWhenTheUsuarioIsMissing() {
        TecnicoId tecnicoId = TecnicoId.nueva();
        when(disponibilidadRepository.buscarDisponiblesEnRadio(any(), anyDouble(), any(), any(), any()))
                .thenReturn(List.of(new TecnicoCercano(tecnicoId, 1.0)));
        when(tecnicoRepository.buscarPorIds(any())).thenReturn(List.of(tecnico(tecnicoId, 7L)));
        when(usuarioRepository.buscarPorIds(any())).thenReturn(List.of());

        var response = useCase.buscar(new Point(7.8, -72.5), 5.0, Set.of(), null);

        assertThat(response).hasSize(1);
        assertThat(response.get(0).nombre()).isEqualTo("Técnico");
        assertThat(response.get(0).telefono()).isNull();
    }

    @Test
    void buscarSkipsProjectionsWithoutAnActiveTechnician() {
        TecnicoId tecnicoId = TecnicoId.nueva();
        when(disponibilidadRepository.buscarDisponiblesEnRadio(any(), anyDouble(), any(), any(), any()))
                .thenReturn(List.of(new TecnicoCercano(tecnicoId, 1.0)));
        when(tecnicoRepository.buscarPorIds(any())).thenReturn(List.of());

        assertThat(useCase.buscar(new Point(7.8, -72.5), 5.0, Set.of(), null)).isEmpty();
    }

    private Tecnico tecnico(TecnicoId id, Long usuarioId) {
        return Tecnico.reconstituir(id, usuarioId, "1098765001", Set.of(CategoriaServicio.REFRIGERACION),
                EstadoOperativo.DISPONIBLE, EstadoValidacion.APROBADO, null, Set.of(), true,
                new Point(7.8, -72.5), false, null);
    }

    private Usuario usuario(Long id, String nombre) {
        return Usuario.reconstituir(id, nombre, "correo@example.com", "hash", "3001234567", null,
                Rol.TECNICO, java.time.Instant.now(), true, true, 0);
    }
}
