package com.sena.cold_day.core.modules.pagos.infrastructure.repository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.sena.cold_day.core.modules.ot.application.usecases.EstimarTarifaUseCase;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.Presupuesto;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.TarifaEstimada;
import com.sena.cold_day.core.modules.pagos.domain.services.MontoPagoOtPort;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;

/**
 * Calcula el monto a cobrar desde la OT, con las mismas reglas que muestra la
 * app: la visita es la tarifa registrada (o la estimada si aun no se fijo) y el
 * saldo es el presupuesto mas la visita si todavia no se pago.
 */
@Component
public class OtMontoPagoAdapter implements MontoPagoOtPort {

    private final OtRepository otRepository;
    private final EstimarTarifaUseCase estimarTarifa;

    public OtMontoPagoAdapter(OtRepository otRepository, EstimarTarifaUseCase estimarTarifa) {
        this.otRepository = otRepository;
        this.estimarTarifa = estimarTarifa;
    }

    @Override
    public Optional<BigDecimal> montoPara(UUID otId, TipoPago tipo) {
        return otRepository.buscarPorId(OtId.desde(otId))
                .flatMap(ot -> tipo == TipoPago.VISITA ? tarifaVisita(ot) : saldo(ot))
                .filter(monto -> monto.signum() > 0);
    }

    private Optional<BigDecimal> tarifaVisita(Ot ot) {
        if (ot.getTarifaVisita() != null) {
            return Optional.of(ot.getTarifaVisita());
        }
        return estimarTarifa.estimarPara(ot.getUbicacion())
                .filter(tarifa -> !tarifa.fueraDeRango())
                .map(TarifaEstimada::tarifa);
    }

    private Optional<BigDecimal> saldo(Ot ot) {
        Presupuesto presupuesto = ot.getPresupuesto();
        if (presupuesto == null) {
            return Optional.empty();
        }
        BigDecimal total = presupuesto.costoManoObra().add(presupuesto.costoRepuestos());
        if (ot.getVisitaPagadaEn() == null) {
            total = total.add(tarifaVisita(ot).orElse(BigDecimal.ZERO));
        }
        return Optional.of(total);
    }
}
