package com.sena.cold_day.core.modules.administracion.infrastructure.scheduling;

import java.time.Clock;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.sena.cold_day.core.modules.administracion.domain.repository.RepartoCobroRepository;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

/**
 * Libera automaticamente lineas {@code RETENIDO -> LISTO_PARA_PAGO} una vez
 * transcurrida la ventana de retencion (por defecto 48h) sin disputas abiertas.
 */
@Component
public class ProgramadorLiberacionReparto {

    private static final Logger log = LoggerFactory.getLogger(ProgramadorLiberacionReparto.class);

    private final RepartoCobroRepository repartoCobroRepository;
    private final Clock clock;
    private final long ventanaHoras;

    public ProgramadorLiberacionReparto(RepartoCobroRepository repartoCobroRepository, Clock clock,
            @Value("${app.reparto.ventana-retencion-horas:48}") long ventanaHoras) {
        this.repartoCobroRepository = repartoCobroRepository;
        this.clock = clock;
        this.ventanaHoras = ventanaHoras;
    }

    @Scheduled(fixedDelayString = "${app.reparto.liberacion-ms:3600000}")
    @SchedulerLock(name = "liberacionReparto", lockAtMostFor = "PT5M", lockAtLeastFor = "PT10S")
    public void liberar() {
        int liberadas = repartoCobroRepository.liberarRetenidosAnterioresA(
                clock.instant().minus(Duration.ofHours(ventanaHoras)));
        if (liberadas > 0) {
            log.info("Liberadas {} lineas de reparto a LISTO_PARA_PAGO (ventana={}h).", liberadas, ventanaHoras);
        }
    }
}
