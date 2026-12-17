package com.sena.cold_day.core.modules.pagos.application.usecases;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.pagos.application.dto.PagoIniciadoResponse;
import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.exception.MontoPagoNoDisponibleException;
import com.sena.cold_day.core.modules.pagos.domain.repository.PagoRepository;
import com.sena.cold_day.core.modules.pagos.domain.services.MontoPagoOtPort;
import com.sena.cold_day.core.modules.pagos.domain.services.PasarelaPagoPort;
import com.sena.cold_day.core.modules.pagos.domain.services.PasarelaPagoPort.IntencionPago;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;

@Service
public class IniciarPagoUseCase {

    private final PagoRepository pagoRepository;
    private final PasarelaPagoPort pasarela;
    private final Clock clock;
    private final MontoPagoOtPort montos;

    public IniciarPagoUseCase(PagoRepository pagoRepository, PasarelaPagoPort pasarela, Clock clock,
            MontoPagoOtPort montos) {
        this.pagoRepository = pagoRepository;
        this.pasarela = pasarela;
        this.clock = clock;
        this.montos = montos;
    }

    /**
     * El {@code montoSolicitado} de la app se ignora: el cobro usa el monto que
     * el servidor calcula desde la OT, para que nadie pague menos alterando la
     * peticion.
     */
    @Transactional
    public PagoIniciadoResponse iniciar(UUID otId, TipoPago tipo, BigDecimal montoSolicitado,
            String idempotencyKey, String urlRetorno) {
        Optional<Pago> existente = pagoRepository.buscarPorIdempotencyKey(idempotencyKey);
        if (existente.isPresent()) {
            Pago pago = existente.get();
            return PagoIniciadoResponse.from(pago, null);
        }
        BigDecimal monto = montos.montoPara(otId, tipo)
                .orElseThrow(() -> new MontoPagoNoDisponibleException(
                        "La OT no tiene un monto cobrable para el pago " + tipo));
        Pago pago = Pago.iniciar(otId, tipo, pasarela.nombreProveedor(), idempotencyKey, monto, clock.instant());
        IntencionPago intencion = pasarela.crearIntencion(pago, urlRetorno);
        pago.asignarReferenciaExterna(intencion.referenciaExterna());
        Pago guardado = pagoRepository.save(pago);
        return PagoIniciadoResponse.from(guardado, intencion.checkoutUrl());
    }
}
