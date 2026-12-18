package com.sena.cold_day.core.modules.administracion.infrastructure.listeners;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.sena.cold_day.core.modules.administracion.application.usecases.SaldarLiquidacionPagadaEnLineaUseCase;
import com.sena.cold_day.core.modules.administracion.domain.events.LiquidacionRegistrada;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.pagos.domain.events.PagoAprobado;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;

/** Tras el commit, salda la comision de una orden cuyo saldo se pago en linea. */
@Component
public class SaldarLiquidacionListener {

    private static final Logger log = LoggerFactory.getLogger(SaldarLiquidacionListener.class);

    private final SaldarLiquidacionPagadaEnLineaUseCase saldar;

    public SaldarLiquidacionListener(SaldarLiquidacionPagadaEnLineaUseCase saldar) {
        this.saldar = saldar;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alAprobarPago(PagoAprobado evento) {
        if (evento.tipo() == TipoPago.SALDO) {
            intentar(() -> saldar.saldarSiCorresponde(OtId.desde(evento.otId())), evento.otId());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alRegistrarLiquidacion(LiquidacionRegistrada evento) {
        intentar(() -> saldar.saldarSiCorresponde(evento.liquidacionId()), evento.liquidacionId().valor());
    }

    /** El pago y el cierre ya quedaron guardados: un fallo aqui no los afecta. */
    private static void intentar(Runnable accion, Object id) {
        try {
            accion.run();
        } catch (RuntimeException ex) {
            log.warn("No se pudo saldar la liquidacion pagada en linea: {}", id, ex);
        }
    }
}
