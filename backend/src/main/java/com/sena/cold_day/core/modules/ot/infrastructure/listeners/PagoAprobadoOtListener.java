package com.sena.cold_day.core.modules.ot.infrastructure.listeners;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.sena.cold_day.core.modules.ot.application.usecases.PagarVisitaUseCase;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.pagos.domain.events.PagoAprobado;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;

@Component
public class PagoAprobadoOtListener {

    private static final Logger log = LoggerFactory.getLogger(PagoAprobadoOtListener.class);

    private final PagarVisitaUseCase pagarVisita;

    public PagoAprobadoOtListener(PagarVisitaUseCase pagarVisita) {
        this.pagarVisita = pagarVisita;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPagoAprobado(PagoAprobado evento) {
        if (evento.tipo() != TipoPago.VISITA) {
            return;
        }
        try {
            pagarVisita.confirmarDesdePasarela(OtId.desde(evento.otId()));
        } catch (RuntimeException ex) {
            log.warn("No se pudo marcar la visita pagada en la OT {} tras pago {}",
                    evento.otId(), evento.pagoId(), ex);
        }
    }
}
