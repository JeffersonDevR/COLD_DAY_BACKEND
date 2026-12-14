package com.sena.cold_day.core.modules.administracion.application.usecases;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.administracion.domain.entities.Disputa;
import com.sena.cold_day.core.modules.administracion.domain.events.DisputaAbierta;
import com.sena.cold_day.core.modules.administracion.domain.events.DisputaResuelta;
import com.sena.cold_day.core.modules.administracion.domain.repository.DisputaRepository;
import com.sena.cold_day.core.modules.administracion.domain.repository.RepartoCobroRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.DisputaId;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoReparto;
import com.sena.cold_day.core.modules.administracion.infrastructure.scheduling.ProgramadorLiberacionReparto;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;

class RepartoDisputaListenerTest {

    private final Instant now = Instant.parse("2026-12-14T10:00:00Z");

    @Test
    void congelaYLiberaSegunDisputa() {
        DisputaRepository disputaRepo = mock(DisputaRepository.class);
        RepartoCobroRepository repartoRepo = mock(RepartoCobroRepository.class);
        UUID otUuid = UUID.randomUUID();
        Disputa disputa = Disputa.abrir(OtId.desde(otUuid), "Falla persiste", now);
        DisputaId disputaId = disputa.getId();

        when(disputaRepo.buscarPorId(disputaId)).thenReturn(Optional.of(disputa));

        var listener = new RepartoDisputaListener(disputaRepo, repartoRepo);
        listener.alAbrirDisputa(new DisputaAbierta(disputaId));
        verify(repartoRepo).actualizarEstadoPorOt(otUuid, EstadoReparto.RETENIDO, EstadoReparto.EN_DISPUTA);

        listener.alResolverDisputa(new DisputaResuelta(disputaId, true));
        verify(repartoRepo).actualizarEstadoPorOt(otUuid, EstadoReparto.EN_DISPUTA, EstadoReparto.LISTO_PARA_PAGO);

        listener.alResolverDisputa(new DisputaResuelta(disputaId, false));
        verify(repartoRepo).actualizarEstadoPorOt(otUuid, EstadoReparto.EN_DISPUTA, EstadoReparto.REVERTIDO);
    }

    @Test
    void programadorLiberaRetenidosConVentana48h() {
        RepartoCobroRepository repartoRepo = mock(RepartoCobroRepository.class);
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        var programador = new ProgramadorLiberacionReparto(repartoRepo, clock, 48);
        programador.liberar();

        verify(repartoRepo).liberarRetenidosAnterioresA(Instant.parse("2026-12-12T10:00:00Z"));
    }
}
