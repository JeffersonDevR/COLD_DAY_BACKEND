package com.sena.cold_day.core.modules.pagos.domain.exception;

import com.sena.cold_day.core.modules.pagos.domain.valueobjects.PagoId;

public class PagoNoEncontradoException extends RuntimeException {

    public PagoNoEncontradoException(PagoId id) {
        super("Pago no encontrado: " + id.valor());
    }

    public PagoNoEncontradoException(String referencia) {
        super("Pago no encontrado para referencia: " + referencia);
    }
}
