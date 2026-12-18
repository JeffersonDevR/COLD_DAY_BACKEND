package com.sena.cold_day.core.modules.administracion.application.usecases;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.pagos.domain.repository.PagoRepository;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.EstadoPago;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;

/**
 * Salda la deuda del tecnico cuando el cliente pago el saldo en linea: el dinero lo
 * tiene la plataforma, no el. Corre tras aprobarse el pago y tras registrarse la
 * liquidacion, para que el orden en que se confirmen no deje al tecnico bloqueado.
 * Transaccion propia: se invoca despues del commit de otra.
 */
@Service
public class SaldarLiquidacionPagadaEnLineaUseCase {

    private final LiquidacionRepository liquidaciones;
    private final PagoRepository pagos;
    private final VerificarComprobanteUseCase verificar;

    public SaldarLiquidacionPagadaEnLineaUseCase(LiquidacionRepository liquidaciones, PagoRepository pagos,
            VerificarComprobanteUseCase verificar) {
        this.liquidaciones = liquidaciones;
        this.pagos = pagos;
        this.verificar = verificar;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saldarSiCorresponde(OtId otId) {
        liquidaciones.buscarPorOt(otId).ifPresent(this::saldar);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saldarSiCorresponde(LiquidacionId id) {
        liquidaciones.buscarPorId(id).ifPresent(this::saldar);
    }

    private void saldar(Liquidacion liquidacion) {
        if (liquidacion.admiteArchivo() && saldoPagadoEnLinea(liquidacion.getOtId())) {
            verificar.saldarPorPasarela(liquidacion.getId());
        }
    }

    private boolean saldoPagadoEnLinea(OtId otId) {
        return pagos.buscarPorOt(otId.valor()).stream()
                .anyMatch(pago -> pago.getTipo() == TipoPago.SALDO && pago.getEstado() == EstadoPago.APROBADO);
    }
}
