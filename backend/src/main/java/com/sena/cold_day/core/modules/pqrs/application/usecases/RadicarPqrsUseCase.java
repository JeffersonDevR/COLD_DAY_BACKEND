package com.sena.cold_day.core.modules.pqrs.application.usecases;

import java.time.Clock;
import java.time.Instant;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.pqrs.domain.aggregates.SolicitudPqrs;
import com.sena.cold_day.core.modules.pqrs.domain.repository.SolicitudPqrsRepository;
import com.sena.cold_day.core.modules.pqrs.domain.valueobjects.TipoPqrs;

@Service
public class RadicarPqrsUseCase {

    private final SolicitudPqrsRepository repository;
    private final Clock clock;

    public RadicarPqrsUseCase(SolicitudPqrsRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public SolicitudPqrs radicar(Long usuarioId, UUID otId, TipoPqrs tipo, String descripcion) {
        Instant ahora = clock.instant();
        int anio = Year.from(ahora.atZone(ZoneOffset.UTC)).getValue();
        long secuencia = repository.siguienteSecuencia();
        String numeroRadicado = "PQRS-%d-%06d".formatted(anio, secuencia);

        SolicitudPqrs solicitud = SolicitudPqrs.radicar(
                numeroRadicado, usuarioId, otId, tipo, descripcion, ahora);
        return repository.guardar(solicitud);
    }
}
