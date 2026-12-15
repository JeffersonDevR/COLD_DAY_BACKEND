package com.sena.cold_day.core.modules.pqrs.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sena.cold_day.core.modules.pqrs.domain.aggregates.SolicitudPqrs;
import com.sena.cold_day.core.modules.pqrs.domain.exception.SolicitudPqrsNoEncontradaException;
import com.sena.cold_day.core.modules.pqrs.domain.repository.SolicitudPqrsRepository;
import com.sena.cold_day.core.modules.pqrs.domain.valueobjects.CalculadoraDiasHabiles;
import com.sena.cold_day.core.modules.pqrs.domain.valueobjects.EstadoPqrs;
import com.sena.cold_day.core.modules.pqrs.domain.valueobjects.TipoPqrs;

@ExtendWith(MockitoExtension.class)
class PqrsUseCasesTest {

    @Mock
    private SolicitudPqrsRepository repository;

    @Test
    void calculadoraDiasHabilesSaltaFinesDeSemana() {
        // Martes 2026-12-15 + 15 dias habiles (3 semanas exactas) -> Martes 2027-01-05
        Instant inicio = Instant.parse("2026-12-15T15:00:00Z");
        Instant limite = CalculadoraDiasHabiles.sumarDiasHabiles(inicio, 15);
        assertThat(limite).isEqualTo(Instant.parse("2027-01-05T15:00:00Z"));
    }

    @Test
    void radicarGeneraRadicadoYFechaLimite() {
        Instant ahora = Instant.parse("2026-12-15T15:00:00Z");
        when(repository.siguienteSecuencia()).thenReturn(42L);
        when(repository.guardar(any())).thenAnswer(inv -> inv.getArgument(0));

        RadicarPqrsUseCase useCase = new RadicarPqrsUseCase(repository, Clock.fixed(ahora, ZoneOffset.UTC));
        SolicitudPqrs creada = useCase.radicar(null, null, TipoPqrs.QUEJA, "Demora en visita");

        assertThat(creada.getNumeroRadicado()).isEqualTo("PQRS-2026-000042");
        assertThat(creada.getEstado()).isEqualTo(EstadoPqrs.ABIERTA);
        assertThat(creada.getFechaCreacionUtc()).isEqualTo(ahora);
        assertThat(creada.getFechaLimiteRespuestaUtc()).isEqualTo(Instant.parse("2027-01-05T15:00:00Z"));
    }

    @Test
    void consultarLanzaExcepcionSiNoExiste() {
        when(repository.buscarPorNumeroRadicado("PQRS-2026-999999")).thenReturn(Optional.empty());
        ConsultarPqrsUseCase useCase = new ConsultarPqrsUseCase(repository);

        assertThatThrownBy(() -> useCase.consultar("PQRS-2026-999999"))
                .isInstanceOf(SolicitudPqrsNoEncontradaException.class);
    }
}
