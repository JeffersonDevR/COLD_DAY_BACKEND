package com.sena.cold_day.core.modules.pagos.domain.exception;

/** La OT no tiene un monto cobrable para el tipo de pago pedido. */
public class MontoPagoNoDisponibleException extends RuntimeException {

    public MontoPagoNoDisponibleException(String mensaje) {
        super(mensaje);
    }
}
