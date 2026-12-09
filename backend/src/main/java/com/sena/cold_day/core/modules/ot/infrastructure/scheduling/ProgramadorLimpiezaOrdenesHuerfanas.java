package com.sena.cold_day.core.modules.ot.infrastructure.scheduling;

import org.springframework.scheduling.annotation.Scheduled;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.stereotype.Component;

import com.sena.cold_day.core.modules.ot.application.usecases.LimpiarOrdenesHuerfanasUseCase;

@Component
public class ProgramadorLimpiezaOrdenesHuerfanas {

    private final LimpiarOrdenesHuerfanasUseCase limpiarOrdenes;

    public ProgramadorLimpiezaOrdenesHuerfanas(LimpiarOrdenesHuerfanasUseCase limpiarOrdenes) {
        this.limpiarOrdenes = limpiarOrdenes;
    }

    @SchedulerLock(name = "limpiezaOrdenesHuerfanas", lockAtMostFor = "PT2M", lockAtLeastFor = "PT0S")
    @Scheduled(fixedDelayString = "${app.ot.limpieza-huerfanos-ms:300000}")
    public void limpiar() {
        limpiarOrdenes.ejecutar();
    }
}
