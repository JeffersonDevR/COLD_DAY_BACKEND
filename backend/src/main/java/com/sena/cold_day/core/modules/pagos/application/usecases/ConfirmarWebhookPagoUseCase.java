package com.sena.cold_day.core.modules.pagos.application.usecases;

import java.math.BigDecimal;
import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.exception.PagoNoEncontradoException;
import com.sena.cold_day.core.modules.pagos.domain.exception.WebhookInvalidoException;
import com.sena.cold_day.core.modules.pagos.domain.repository.PagoRepository;
import com.sena.cold_day.core.modules.pagos.domain.services.PasarelaPagoPort;

@Service
public class ConfirmarWebhookPagoUseCase {

    private final PagoRepository pagoRepository;
    private final PasarelaPagoPort pasarela;
    private final Clock clock;

    public ConfirmarWebhookPagoUseCase(PagoRepository pagoRepository, PasarelaPagoPort pasarela, Clock clock) {
        this.pagoRepository = pagoRepository;
        this.pasarela = pasarela;
        this.clock = clock;
    }

    @Transactional
    public Pago confirmar(String referenciaExterna, String estadoExterno, BigDecimal monto,
            String moneda, long timestamp, String firma) {
        return confirmar(referenciaExterna, estadoExterno, monto, moneda, timestamp, firma, null, null);
    }

    @Transactional
    public Pago confirmar(String referenciaExterna, String estadoExterno, BigDecimal monto,
            String moneda, long timestamp, String firma, String payloadCrudo, String headersFirma) {
        if (!pasarela.verificarFirmaWebhook(referenciaExterna, estadoExterno, monto, moneda, timestamp, firma)) {
            throw new WebhookInvalidoException("Firma de webhook invalida");
        }
        Pago pago = pagoRepository.buscarPorReferenciaExterna(referenciaExterna)
                .orElseThrow(() -> new PagoNoEncontradoException(referenciaExterna));

        if (monto == null || pago.getMonto().compareTo(monto) != 0) {
            throw new WebhookInvalidoException("El monto del webhook no coincide con el pago registrado");
        }
        if (moneda == null || !pago.getMoneda().equalsIgnoreCase(moneda)) {
            throw new WebhookInvalidoException("La moneda del webhook no coincide");
        }

        var ahora = clock.instant();
        if ("APPROVED".equalsIgnoreCase(estadoExterno) || "APROBADO".equalsIgnoreCase(estadoExterno)) {
            pago.aprobar(ahora);
        } else if ("DECLINED".equalsIgnoreCase(estadoExterno) || "RECHAZADO".equalsIgnoreCase(estadoExterno)
                || "VOIDED".equalsIgnoreCase(estadoExterno) || "ERROR".equalsIgnoreCase(estadoExterno)) {
            pago.rechazar(ahora);
        } else {
            throw new WebhookInvalidoException("Estado de webhook no soportado: " + estadoExterno);
        }

        String headers = headersFirma != null ? headersFirma : ("firma=" + firma);
        pago.registrarAuditoriaWebhook(payloadCrudo, headers, referenciaExterna, ahora);
        return pagoRepository.save(pago);
    }
}
