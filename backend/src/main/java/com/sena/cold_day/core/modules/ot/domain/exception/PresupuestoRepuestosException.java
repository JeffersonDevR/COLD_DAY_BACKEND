package com.sena.cold_day.core.modules.ot.domain.exception;

/**
 * El presupuesto no esta en el punto que pide la accion: el cliente intenta
 * aprobarlo con los repuestos sin precio, o el tecnico intenta completar unos
 * repuestos que no estan pendientes. Se responde 409 y no se escribe nada.
 */
public class PresupuestoRepuestosException extends RuntimeException {

    public PresupuestoRepuestosException(String mensaje) {
        super(mensaje);
    }
}
