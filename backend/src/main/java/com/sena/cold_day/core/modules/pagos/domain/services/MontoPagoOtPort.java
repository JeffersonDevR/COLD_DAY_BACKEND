package com.sena.cold_day.core.modules.pagos.domain.services;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;

/**
 * Puerto que calcula en el servidor cuanto se cobra por una OT. El monto nunca
 * viene de la app: un cliente podria pagar menos alterando la peticion.
 * Vacio cuando no hay monto cobrable (OT inexistente, tarifa fuera de rango,
 * presupuesto aun no emitido).
 */
public interface MontoPagoOtPort {

    Optional<BigDecimal> montoPara(UUID otId, TipoPago tipo);
}
