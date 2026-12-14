package com.sena.cold_day.core.modules.administracion.domain.valueobjects;

/** Por que concepto recibe cada parte su porcion del cobro. */
public enum ConceptoReparto {
    /** Mano de obra mas la visita, del tecnico. */
    MANO_DE_OBRA,
    /** Repuestos que puso el tecnico sin proveedor de la plataforma. */
    REPUESTOS_PROPIOS,
    /** Repuestos que cobro un proveedor al aceptar el pedido. */
    REPUESTOS_PROVEEDOR,
    /** Suma de las comisiones: lo que se queda la plataforma. */
    COMISION
}
