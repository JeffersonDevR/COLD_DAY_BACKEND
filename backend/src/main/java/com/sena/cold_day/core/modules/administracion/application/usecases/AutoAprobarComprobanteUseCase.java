package com.sena.cold_day.core.modules.administracion.application.usecases;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoLiquidacion;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;

/**
 * Temporal, mientras no hay pasarela de pagos (Wompi u otra): si la bandera
 * {@code app.consignacion.autoaprobar} está encendida, la consignación que llega con su archivo
 * (PDF o imagen, ya validado al subirlo) se aprueba sola y libera al técnico. Admin/Contable pueden
 * revocarla después. Nunca rechaza: ante cualquier duda queda en verificación para una persona.
 */
@Service
public class AutoAprobarComprobanteUseCase {

    private static final Logger log = LoggerFactory.getLogger(AutoAprobarComprobanteUseCase.class);

    private final LiquidacionRepository liquidaciones;
    private final VerificarComprobanteUseCase verificar;
    private final boolean autoaprobar;

    public AutoAprobarComprobanteUseCase(LiquidacionRepository liquidaciones, VerificarComprobanteUseCase verificar,
            @Value("${app.consignacion.autoaprobar:false}") boolean autoaprobar) {
        this.liquidaciones = liquidaciones;
        this.verificar = verificar;
        this.autoaprobar = autoaprobar;
    }

    /** Nunca lanza: corre después del commit, y un fallo aquí no debe afectar a quien subió el comprobante. */
    public void aprobarSiCorresponde(LiquidacionId id) {
        if (!autoaprobar) {
            return;
        }
        try {
            Liquidacion liquidacion = liquidaciones.buscarPorId(id).orElse(null);
            if (liquidacion == null || liquidacion.getEstado() != EstadoLiquidacion.EN_VERIFICACION
                    || !liquidacion.tieneArchivo() || liquidacion.fueRevocada()) {
                return;
            }
            verificar.aprobarAutomaticamente(id);
            log.info("Consignación aprobada automáticamente: liquidacionId={}", id.valor());
        } catch (RuntimeException e) {
            // Incluye el conflicto de concurrencia: si una persona decidió antes, gana la persona.
            log.warn("No se aprobó automáticamente la consignación liquidacionId={}: {}", id.valor(),
                    e.getClass().getSimpleName());
        }
    }
}
