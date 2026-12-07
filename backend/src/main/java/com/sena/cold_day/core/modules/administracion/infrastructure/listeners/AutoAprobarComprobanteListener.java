package com.sena.cold_day.core.modules.administracion.infrastructure.listeners;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.sena.cold_day.core.modules.administracion.application.usecases.AutoAprobarComprobanteUseCase;
import com.sena.cold_day.core.modules.administracion.domain.events.ComprobanteCargado;

/** Tras el commit del comprobante, intenta la aprobación automática en segundo plano. */
@Component
public class AutoAprobarComprobanteListener {

    private final AutoAprobarComprobanteUseCase autoAprobar;

    public AutoAprobarComprobanteListener(AutoAprobarComprobanteUseCase autoAprobar) {
        this.autoAprobar = autoAprobar;
    }

    @Async("comprobanteExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void alCargarComprobante(ComprobanteCargado evento) {
        autoAprobar.aprobarSiCorresponde(evento.liquidacionId());
    }
}
