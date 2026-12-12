package com.sena.cold_day.core.modules.proveedores.domain.exception;

/**
 * Algun pedido de repuestos de la orden sigue abierto o se acepto sin precio:
 * todavia no se puede calcular el total de repuestos del presupuesto (409).
 */
public class RepuestosSinPrecioException extends RuntimeException {

    public RepuestosSinPrecioException() {
        super("Faltan precios de proveedores para completar el presupuesto");
    }
}
