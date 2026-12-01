package com.sena.cold_day.core.modules.ot.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.clientes.domain.aggregates.Cliente;
import com.sena.cold_day.core.modules.clientes.domain.repository.ClienteRepository;
import com.sena.cold_day.core.modules.clientes.domain.valueobjects.ClienteId;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.entities.OfertaOt;
import com.sena.cold_day.core.modules.ot.domain.repository.OfertaOtRepository;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OfertaEstado;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.CategoriaServicio;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.usuarios.domain.repository.UsuarioRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.domain.Point;

/** Quien es cliente y tecnico no ve las ofertas de sus propias ordenes. */
class ListarOfertasTecnicoUseCaseTest {

    private static final Instant AHORA = Instant.parse("2026-09-14T10:00:00Z");
    private static final UsuarioId USUARIO = new UsuarioId(7L);

    private final OfertaOtRepository ofertas = mock(OfertaOtRepository.class);
    private final OtRepository ots = mock(OtRepository.class);
    private final TecnicoRepository tecnicos = mock(TecnicoRepository.class);
    private final ClienteRepository clientes = mock(ClienteRepository.class);
    private final ListarOfertasTecnicoUseCase useCase = new ListarOfertasTecnicoUseCase(ofertas, ots, tecnicos,
            clientes, mock(UsuarioRepository.class), Clock.fixed(AHORA, ZoneOffset.UTC));

    private final ClienteId propio = ClienteId.nueva();
    private final Ot ordenPropia = orden(propio);
    private final Ot ordenAjena = orden(ClienteId.nueva());

    @Test
    void noListaOfertasDeSusPropiasOrdenes() {
        prepararDosOfertas();
        Cliente cliente = mock(Cliente.class);
        when(cliente.getId()).thenReturn(propio);
        when(clientes.findByUsuarioId(USUARIO)).thenReturn(Optional.of(cliente));

        assertThat(useCase.listar(USUARIO)).extracting(resumen -> resumen.oferta().getOtId())
                .containsExactly(ordenAjena.getId());
    }

    @Test
    void sinPerfilDeClienteListaTodo() {
        prepararDosOfertas();
        when(clientes.findByUsuarioId(USUARIO)).thenReturn(Optional.empty());

        assertThat(useCase.listar(USUARIO)).hasSize(2);
    }

    private void prepararDosOfertas() {
        TecnicoId tecnicoId = TecnicoId.nueva();
        Tecnico tecnico = mock(Tecnico.class);
        when(tecnico.getId()).thenReturn(tecnicoId);
        when(tecnicos.findByUsuarioIdAndActivoTrue(7L)).thenReturn(Optional.of(tecnico));
        when(ofertas.listarPorTecnico(tecnicoId, OfertaEstado.PENDIENTE))
                .thenReturn(List.of(oferta(ordenPropia, tecnicoId), oferta(ordenAjena, tecnicoId)));
        when(ots.buscarPorIds(any())).thenReturn(List.of(ordenPropia, ordenAjena));
    }

    private static OfertaOt oferta(Ot ot, TecnicoId tecnicoId) {
        return OfertaOt.crear(ot.getId(), tecnicoId, 10.0, AHORA, AHORA.plusSeconds(60));
    }

    private static Ot orden(ClienteId clienteId) {
        return Ot.crear(clienteId, CategoriaServicio.REFRIGERACION, "No enciende", List.of(), "Calle 1",
                new Point(7.89, -72.49), AHORA);
    }
}
